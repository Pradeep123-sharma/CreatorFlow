package com.autodm.service;

import com.autodm.entity.AutomationKeyword;
import com.autodm.entity.AutomationRule;
import com.autodm.enums.MatchType;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

@Service
public class KeywordMatchingService {

    private static final Pattern NON_WORD_PATTERN = Pattern.compile("[^\\p{L}\\p{M}\\p{N}\\s]+");
    private static final Pattern WHITESPACE_PATTERN = Pattern.compile("\\s+");
    private static final Pattern REPEATED_CHAR_PATTERN = Pattern.compile("(.)\\1+");

    /**
     * Canonical Hinglish spelling-variant groups. Any two tokens resolving to the
     * same canonical key are treated as equivalent during matching.
     * Keys and values should already be in collapsed-repeated-letter form.
     */
    private static final Map<String, String> HINGLISH_VARIANTS = Map.ofEntries(
            // bhejo
            entry("bhejo", "bhejo"),
            entry("bhej", "bhejo"),
            entry("bhejdo", "bhejo"),
            entry("bhejde", "bhejo"),
            entry("bhejiye", "bhejo"),
            entry("bhejna", "bhejo"),
            entry("bhejye", "bhejo"),
            // chahiye
            entry("chahiye", "chahiye"),
            entry("chahie", "chahiye"),
            entry("chaiye", "chahiye"),
            entry("chaie", "chahiye"),
            entry("chahye", "chahiye"),
            entry("chaye", "chahiye"),
            entry("chahiy", "chahiye"),
            entry("chaiy", "chahiye"),
            // dedo
            entry("dedo", "dedo"),
            entry("dede", "dedo"),
            entry("dijiye", "dedo"),
            entry("dijie", "dedo"),
            entry("dena", "dedo"),
            // kardo
            entry("kardo", "kardo"),
            entry("karde", "kardo"),
            entry("kijiye", "kardo"),
            entry("kijie", "kardo"),
            entry("karo", "kardo"),
            // batao
            entry("batao", "batao"),
            entry("batado", "batao"),
            entry("batade", "batao"),
            entry("bataiye", "batao"),
            entry("batana", "batao"),
            entry("btao", "batao"),
            entry("btado", "batao"),
            // kaise
            entry("kaise", "kaise"),
            entry("kese", "kaise"),
            entry("kaisse", "kaise"),
            entry("kaisa", "kaise"),
            entry("kesa", "kaise"),
            // kahan
            entry("kahan", "kahan"),
            entry("kaha", "kahan"),
            entry("kha", "kahan"),
            entry("kidhar", "kahan"),
            // milega
            entry("milega", "milega"),
            entry("milegi", "milega"),
            entry("milenga", "milega"),
            entry("milta", "milega"),
            entry("milti", "milega"),
            // please
            entry("please", "please"),
            entry("pls", "please"),
            entry("plz", "please"),
            entry("plis", "please"),
            entry("pleas", "please"),
            // video
            entry("video", "video"),
            entry("vedio", "video"),
            entry("vdo", "video"),
            // course
            entry("course", "course"),
            entry("cource", "course"),
            entry("kors", "course"),
            entry("cours", "course"),
            // price
            entry("price", "price"),
            entry("prise", "price"),
            entry("kimat", "price"),
            entry("kemat", "price"),
            // photo
            entry("photo", "photo"),
            entry("foto", "photo"),
            entry("fotu", "photo"),
            // bhai
            entry("bhai", "bhai"),
            entry("bhaiya", "bhai"),
            entry("bhaya", "bhai"),
            // haan
            entry("han", "han"),
            entry("ha", "han"),
            // nahi
            entry("nahi", "nahi"),
            entry("nhi", "nahi"),
            entry("nahin", "nahi"),
            // jaldi
            entry("jaldi", "jaldi"),
            entry("jldi", "jaldi"),
            entry("jld", "jaldi"),
            // karna
            entry("karna", "karna"),
            entry("krna", "karna"),
            entry("karne", "karna"),
            entry("krne", "karna"),
            // naam
            entry("nam", "nam"),
            // samjhao
            entry("samjhao", "samjhao"),
            entry("samjha", "samjhao"),
            entry("smjhao", "samjhao"),
            entry("smjha", "samjhao"),
            // link
            entry("link", "link"),
            entry("lnk", "link"),
            entry("linq", "link"),
            entry("lynq", "link")
    );

    private static Map.Entry<String, String> entry(String key, String value) {
        return Map.entry(key, value);
    }

    public boolean matches(
            String commentText,
            String keyword,
            MatchType matchType
    ) {
        if (commentText == null || keyword == null || matchType == null) {
            return false;
        }

        String trimmedComment = basicNormalize(commentText);
        String trimmedKeyword = basicNormalize(keyword);

        if (trimmedComment.isBlank() || trimmedKeyword.isBlank()) {
            return false;
        }

        String cleanedKeyword = stripEmojisAndPunctuation(trimmedKeyword);
        if (cleanedKeyword.isBlank()) {
            // Pure emoji or symbol keyword fallback
            return switch (matchType) {
                case EXACT -> trimmedComment.equals(trimmedKeyword);
                case CONTAINS -> trimmedComment.contains(trimmedKeyword);
            };
        }

        String cleanedComment = stripEmojisAndPunctuation(trimmedComment);
        if (cleanedComment.isBlank()) {
            return false;
        }

        List<String> commentTokens = tokenizeNormalized(cleanedComment);
        List<String> keywordTokens = tokenizeNormalized(cleanedKeyword);

        if (commentTokens.isEmpty() || keywordTokens.isEmpty()) {
            return false;
        }

        return switch (matchType) {
            case EXACT -> matchesExactTokens(commentTokens, keywordTokens);
            case CONTAINS -> matchesContainsTokens(cleanedComment, cleanedKeyword, commentTokens, keywordTokens);
        };
    }

    public boolean matchesAnyKeyword(
            AutomationRule rule,
            String commentText
    ) {
        if (rule == null
                || !rule.isActive()
                || rule.getKeywords() == null
                || rule.getKeywords().isEmpty()
                || commentText == null
                || commentText.isBlank()) {
            return false;
        }

        for (AutomationKeyword keywordEntry : rule.getKeywords()) {
            if (keywordEntry != null && matches(
                    commentText,
                    keywordEntry.getKeyword(),
                    keywordEntry.getMatchType()
            )) {
                return true;
            }
        }

        return false;
    }

    public Optional<AutomationRule> findMatchingRule(
            List<AutomationRule> eligibleRules,
            String commentText
    ) {
        if (eligibleRules == null
                || eligibleRules.isEmpty()
                || commentText == null
                || commentText.isBlank()) {
            return Optional.empty();
        }

        return eligibleRules.stream()
                .filter(Objects::nonNull)
                .filter(AutomationRule::isActive)
                .filter(rule -> matchesAnyKeyword(rule, commentText))
                .min(
                        Comparator
                                .comparingInt(AutomationRule::getPriority)
                                .thenComparing(
                                        AutomationRule::getId,
                                        Comparator.nullsLast(Comparator.naturalOrder())
                                )
                );
    }

    private boolean matchesExactTokens(List<String> commentTokens, List<String> keywordTokens) {
        if (commentTokens.size() != keywordTokens.size()) {
            return false;
        }
        for (int i = 0; i < keywordTokens.size(); i++) {
            if (!tokensMatch(commentTokens.get(i), keywordTokens.get(i))) {
                return false;
            }
        }
        return true;
    }

    private boolean matchesContainsTokens(
            String cleanedComment,
            String cleanedKeyword,
            List<String> commentTokens,
            List<String> keywordTokens
    ) {
        if (cleanedComment.contains(cleanedKeyword)) {
            return true;
        }

        int windowSize = keywordTokens.size();
        if (commentTokens.size() < windowSize) {
            return false;
        }

        for (int start = 0; start <= commentTokens.size() - windowSize; start++) {
            boolean allMatched = true;
            for (int offset = 0; offset < windowSize; offset++) {
                if (!tokensMatch(commentTokens.get(start + offset), keywordTokens.get(offset))) {
                    allMatched = false;
                    break;
                }
            }
            if (allMatched) {
                return true;
            }
        }

        return false;
    }

    private boolean tokensMatch(String commentToken, String keywordToken) {
        if (commentToken.equals(keywordToken)) {
            return true;
        }

        String commentVariant = HINGLISH_VARIANTS.get(commentToken);
        String keywordVariant = HINGLISH_VARIANTS.get(keywordToken);
        if (commentVariant != null && commentVariant.equals(keywordVariant)) {
            return true;
        }

        int threshold = fuzzyThreshold(keywordToken, commentToken);
        if (threshold <= 0) {
            return false;
        }

        return levenshteinDistance(commentToken, keywordToken) <= threshold;
    }

    static int fuzzyThreshold(String keywordToken, String commentToken) {
        int minLen = Math.min(keywordToken.length(), commentToken.length());
        int maxLen = Math.max(keywordToken.length(), commentToken.length());
        if (minLen <= 2 || maxLen <= 3) {
            return 0;
        }
        if (maxLen <= 6) {
            return 1;
        }
        return 2;
    }

    static int levenshteinDistance(String a, String b) {
        int lenA = a.length();
        int lenB = b.length();
        if (lenA == 0) {
            return lenB;
        }
        if (lenB == 0) {
            return lenA;
        }

        int[] prev = new int[lenB + 1];
        int[] curr = new int[lenB + 1];

        for (int j = 0; j <= lenB; j++) {
            prev[j] = j;
        }

        for (int i = 1; i <= lenA; i++) {
            curr[0] = i;
            char ca = a.charAt(i - 1);
            for (int j = 1; j <= lenB; j++) {
                int cost = (ca == b.charAt(j - 1)) ? 0 : 1;
                curr[j] = Math.min(
                        Math.min(curr[j - 1] + 1, prev[j] + 1),
                        prev[j - 1] + cost
                );
            }
            int[] tmp = prev;
            prev = curr;
            curr = tmp;
        }

        return prev[lenB];
    }

    private String basicNormalize(String text) {
        return WHITESPACE_PATTERN.matcher(text.strip().toLowerCase(Locale.ROOT)).replaceAll(" ");
    }

    private String stripEmojisAndPunctuation(String text) {
        String stripped = NON_WORD_PATTERN.matcher(text).replaceAll(" ");
        return WHITESPACE_PATTERN.matcher(stripped).replaceAll(" ").strip();
    }

    private List<String> tokenizeNormalized(String cleanedText) {
        String[] rawTokens = WHITESPACE_PATTERN.split(cleanedText);
        List<String> tokens = new ArrayList<>(rawTokens.length);
        for (String raw : rawTokens) {
            if (!raw.isBlank()) {
                tokens.add(normalizeToken(raw));
            }
        }
        return tokens;
    }

    private String normalizeToken(String token) {
        String collapsed = REPEATED_CHAR_PATTERN.matcher(token).replaceAll("$1");
        return stemPlural(collapsed);
    }

    private String stemPlural(String token) {
        int len = token.length();
        if (len <= 3) {
            return token;
        }
        if (len > 4 && token.endsWith("ies")) {
            return token.substring(0, len - 3) + "y";
        }
        if (len > 4 && (token.endsWith("ches")
                || token.endsWith("shes")
                || token.endsWith("xes")
                || token.endsWith("zes"))) {
            return token.substring(0, len - 2);
        }
        if (token.endsWith("s")
                && !token.endsWith("ss")
                && !token.endsWith("us")
                && !token.endsWith("is")) {
            return token.substring(0, len - 1);
        }
        return token;
    }
}
