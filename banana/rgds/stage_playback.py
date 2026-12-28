"""Build the Tube-only runtime from an unpacked, trusted RGDS runtime.
Run with Python 3.11 after compiling native/ and PlaybackSource.java.
The output is a NEW staging directory for the existing squashfs/verity pipeline.
"""
from pathlib import Path
from argparse import ArgumentParser
import json, shutil, zipfile
from qualify_image import inventory

def stage(base, dest, worker, classes):
    repo = Path(__file__).resolve().parents[1]
    if dest.exists() or dest.resolve().is_relative_to(base.resolve()):
        raise ValueError("choose a fresh staging directory outside the input")
    before = inventory(base)
    if not (base/'metadata/jars/tube-public-metadata.jar').is_file():
        raise ValueError('missing Tube metadata runtime')
    shutil.copytree(base, dest, symlinks=True)
    updates = {'app/bin/tube-rgds-wpe':worker,
               'metadata/notice/PlaybackSource.java':repo/'metadata_bridge/PlaybackSource.java'}
    for name in ('web/app.js','web/style.css','preview.py'):
        updates['app/'+name] = repo/name
    for name, source in updates.items():
        path = dest/name
        if path.is_symlink(): raise ValueError(name)
        shutil.copyfile(source, path)
        path.chmod(0o755 if source==worker else 0o644)
    jar = 'metadata/jars/tube-playback.jar'
    if (dest/jar).is_symlink(): raise ValueError(jar)
    with zipfile.ZipFile(dest/jar, 'w') as out:
        out.write(classes/'PlaybackSource.class','PlaybackSource.class')
    (dest/jar).chmod(0o644)
    after = inventory(dest)
    delta = {k for k in before['files'].keys()|after['files'].keys()
             if before['files'].get(k)!=after['files'].get(k)}
    if delta-set(updates)-{jar} or before['aliases']!=after['aliases'] or before['directories']!=after['directories']:
        raise ValueError('unrelated changes')
    after['files'].pop('runtime-manifest.json')
    (dest/'runtime-manifest.json').write_text(json.dumps(after,sort_keys=True,indent=2))
    print('Tube playback changes:', sorted(delta))

if __name__=='__main__':
    parser=ArgumentParser()
    for name in ('base','dest','worker','classes'):parser.add_argument(name,type=Path)
    stage(**vars(parser.parse_args()))
