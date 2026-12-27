#!/usr/bin/env bash
# Offline regular-file dm-verity qualification; no block devices or mounts.
set -Eeuo pipefail
[[ $# == 1 && $(id -u) != 0 ]]
work=$(realpath "$1")
image="$work/tube-rgds-runtime-candidate.squashfs"; tree="$work/tube-rgds-runtime-candidate.verity"
[[ -f "$image" && ! -L "$image" && ! -e "$tree" ]]
size=$(stat -c %s "$image"); (( size > 0 && size % 4096 == 0 )); blocks=$((size/4096))
salt=$(sha256sum "$image" | cut -d' ' -f1)
# Parameters are explicit. A trusted firmware-side receipt, not an SD-side
# sidecar, must pin the root hash and these parameters before any future mount.
opts=(--no-superblock --format=1 --hash=sha256 --data-block-size=4096 --hash-block-size=4096 --data-blocks="$blocks" --salt="$salt")
veritysetup format "${opts[@]}" "$image" "$tree" | tee "$work/evidence/verity-format.txt"
root=$(sed -n 's/^Root hash:[[:space:]]*//p' "$work/evidence/verity-format.txt")
[[ "$root" =~ ^[0-9a-f]{64}$ ]]
veritysetup verify "${opts[@]}" "$image" "$tree" "$root"
tampered="$work/verity-negative-fixture.squashfs"
cp --reflink=auto "$image" "$tampered"
python3 - "$tampered" <<'PY'
import sys
with open(sys.argv[1],"r+b") as f:
    f.seek(4096);v=f.read(1);f.seek(4096);f.write(bytes([v[0]^1]))
PY
if veritysetup verify "${opts[@]}" "$tampered" "$tree" "$root" > "$work/evidence/verity-negative.txt" 2>&1; then
    echo 'tampered fixture unexpectedly verified' >&2; exit 1
fi
python3 - "$work" "$root" "$salt" "$blocks" <<'PY'
import hashlib,json,pathlib,sys
p=pathlib.Path(sys.argv[1])
def file(name):
    path=p/name
    with path.open("rb") as f:
        return {"bytes":path.stat().st_size,"sha256":hashlib.file_digest(f,"sha256").hexdigest()}
data={"algorithm":"sha256","format":1,"superblock":False,"data_block_size":4096,"hash_block_size":4096,"data_blocks":int(sys.argv[4]),"root_hash":sys.argv[2],"salt":sys.argv[3],"image":file("tube-rgds-runtime-candidate.squashfs"),"tree":file("tube-rgds-runtime-candidate.verity"),"tampered_rejected":True,"scope":"regular-file verification only; requires immutable firmware receipt and real device dm-verity qualification; no mount or distribution"}
(p/"evidence/verity-receipt.json").write_text(json.dumps(data,indent=2))
print("TUBE_SD_VERITY_OFFLINE_OK",json.dumps(data))
PY
