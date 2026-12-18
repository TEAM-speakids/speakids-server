package org.sopt.sopkathon.domain.briefing.service;

import org.sopt.sopkathon.domain.briefing.code.BriefingErrorCode;
import org.sopt.sopkathon.global.exception.GeneralException;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class BriefingPersonalizer {

    private static final int JONGSEONG_COUNT = 28;
    private static final String CHILD_NAME_PLACEHOLDER = "{childName}";
    private static final String DEFAULT_DISPLAY_NAME = "아이";

    private static final Set<String> COMPOUND_SURNAMES = Set.of(
            "남궁", "황보", "제갈", "선우", "독고", "서문", "사공"
    );

    private static final String PARTICLE_PATTERN =
            "은|는|이|가|을|를|과|와|의|도|만|에게|한테|에서|부터|까지|처럼|보다|랑|이랑|로|으로";

    // Gemini 응답의 자리표시자를 아동 호칭으로 치환
    public String personalize(String content, String fullName) {

        if (!content.contains(CHILD_NAME_PLACEHOLDER)) {
            return content;
        }

        String displayName = StringUtils.hasText(fullName)
                ? createDisplayName(extractGivenName(fullName))
                : DEFAULT_DISPLAY_NAME;

        return content.replace(CHILD_NAME_PLACEHOLDER, displayName);
    }

    // Gemini 요청 전 아동 이름을 자리표시자로 치환
    public String mask(String content, String fullName) {

        if (!StringUtils.hasText(fullName)) {
            throw new GeneralException(BriefingErrorCode.BRIEFING_MASKING_FAILED);
        }

        String normalizedFullName = fullName.strip();
        String givenName = extractGivenName(normalizedFullName);

        validateAmbiguousName(content, givenName);

        String displayName = createDisplayName(givenName);

        String namePattern = String.join("|",
                Pattern.quote(normalizedFullName),
                Pattern.quote(displayName),
                Pattern.quote(givenName)
        );

        String regex = "(?<![가-힣])"
                + "(?:" + namePattern + ")"
                + "(?=" + PARTICLE_PATTERN + "|\\s|\\p{P}|$)";

        Pattern pattern = Pattern.compile(regex);
        Matcher matcher = pattern.matcher(content);
        String maskedContent = matcher.replaceAll(CHILD_NAME_PLACEHOLDER);

        validateMaskedContent(maskedContent, normalizedFullName, givenName);

        return maskedContent;
    }

    // 한글 종성 유무 판별
    private boolean hasFinalConsonant(char lastChar) {

        return lastChar >= '가' && lastChar <= '힣' && (lastChar - '가') % JONGSEONG_COUNT != 0;
    }

    // 받침 유무에 따른 아동 호칭 생성
    private String createDisplayName(String givenName) {
        char lastChar = givenName.charAt(givenName.length() - 1);

        return hasFinalConsonant(lastChar) ? givenName + "이" : givenName;
    }

    // 성을 제외한 이름 추출
    private String extractGivenName(String fullName) {
        String name = fullName.strip();

        if (name.length() == 1) {
            return name;
        }

        boolean isCompoundSurname = name.length() >= 3 && COMPOUND_SURNAMES.contains(name.substring(0, 2));

        return name.substring(isCompoundSurname ? 2 : 1);
    }

    // 마스킹 후 아동 이름 잔존 여부 검증
    private void validateMaskedContent(String maskedContent, String fullName, String givenName) {

        String escapedName = Pattern.quote(givenName);

        boolean hasFullName = fullName.length() > 1 && maskedContent.contains(fullName);

        boolean hasGivenName;

        if (givenName.length() == 1) {
            String standalonePattern = "(?<![가-힣])"
                    + escapedName
                    + "(?![가-힣])";

            String withParticlePattern = escapedName
                    + "(?=(?:이)?(?:" + PARTICLE_PATTERN + "|아|야)(?:[^가-힣]|$))";

            String regex = String.join("|", standalonePattern, withParticlePattern);

            hasGivenName = Pattern.compile(regex).matcher(maskedContent).find();
        } else {
            hasGivenName = maskedContent.contains(givenName);
        }

        if (hasFullName || hasGivenName) {
            throw new GeneralException(BriefingErrorCode.BRIEFING_MASKING_FAILED);
        }
    }

    // 일반 단어와 구분하기 어려운 단독 외자 검증
    private void validateAmbiguousName(String content, String givenName) {

        if (givenName.length() != 1) {
            return;
        }

        String regex = "(?<![가-힣])"
                + Pattern.quote(givenName)
                + "(?![가-힣])";

        if (Pattern.compile(regex).matcher(content).find()) {
            throw new GeneralException(BriefingErrorCode.BRIEFING_MASKING_FAILED);
        }
    }
}
