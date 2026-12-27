/*
 * Tube AIO localized view counters. GPL-3.0, alongside NewPipeExtractor.
 */
package org.schabi.newpipe.extractor.services.youtube.extractors;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.schabi.newpipe.extractor.exceptions.ParsingException;
import org.schabi.newpipe.extractor.utils.Utils;

public final class LocalizedViewCount {
    private static final Pattern CJK = Pattern.compile("[\\p{IsHangul}\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}]");
    private static final Pattern COUNT = Pattern.compile("([0-9]+(?:[.,][0-9]+)*)((?:천만|千万|千萬|백만|百万|百萬|[천만억조千万萬億兆KMB])?)",
            Pattern.CASE_INSENSITIVE);
    private LocalizedViewCount() {}

    public static long parse(String text, boolean mixed) throws ParsingException {
        String normalized = Normalizer.normalize(text, Normalizer.Form.NFKC)
                .replaceAll("[\\p{Cf}\\p{Zs}\\s]+", " ").trim();
        String numeric = normalized
                .replaceFirst("(?i)^(?:조회\\s*수|視聴回数|观看次数|觀看次數|views?)\\s*[:：]?\\s*", "")
                .replaceFirst("(?i)\\s*(?:회(?:\\s*조회)?|명(?:\\s*(?:시청\\s*중|시청중|시청))?|번|回(?:視聴|再生)?|次(?:观看|觀看|播放)?|人(?:觀看|观看|が視聴中)?|views?|watching(?: now)?)$", "")
                .trim();
        if (normalized.matches("(?i)^(조회\\s*수\\s*없음|조회\\s*없음|視聴回数なし|暂无观看|暫無觀看|no views)$")) {
            return 0;
        }
        Matcher m = COUNT.matcher(numeric.replaceAll("\\s+", ""));
        if (m.matches()) {
            String unit = m.group(2) == null ? "" : m.group(2).toUpperCase(Locale.ROOT);
            String digits = m.group(1);
            try {
                if (unit.isEmpty()) {
                    if (digits.matches("[0-9]+")) return Long.parseLong(digits);
                    if (digits.matches("[0-9]{1,3}(?:,[0-9]{3})+")) return Long.parseLong(digits.replace(",", ""));
                    if (digits.matches("[0-9]{1,3}(?:\\.[0-9]{3})+")) return Long.parseLong(digits.replace(".", ""));
                    // A fractional unscaled view count is not valid.
                    return -1;
                }
                long scale = switch (unit) {
                    case "천", "千", "K" -> 1_000L;
                    case "만", "万", "萬" -> 10_000L;
                    case "M", "백만", "百万", "百萬" -> 1_000_000L;
                    case "천만", "千万", "千萬" -> 10_000_000L;
                    case "억", "億" -> 100_000_000L;
                    case "B" -> 1_000_000_000L;
                    case "조", "兆" -> 1_000_000_000_000L;
                    default -> 0L;
                };
                if (scale == 0 || !digits.matches("[0-9]+(?:[.,][0-9]+)?")) return -1;
                return new BigDecimal(digits.replace(',', '.')).multiply(BigDecimal.valueOf(scale)).longValueExact();
            } catch (ArithmeticException | NumberFormatException ignored) {
                return -1;
            }
        }
        // Never turn an unrecognized East Asian label or unit into a bogus small count.
        if (CJK.matcher(normalized).find()) return -1;
        // Preserve existing extractor behavior in languages outside this patch.
        try {
            return mixed ? Utils.mixedNumberWordToLong(text)
                    : Long.parseLong(Utils.removeNonDigitCharacters(text));
        } catch (NumberFormatException ex) {
            return -1;
        }
    }
}