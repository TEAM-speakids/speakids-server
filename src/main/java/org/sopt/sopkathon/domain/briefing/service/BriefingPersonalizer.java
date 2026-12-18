package org.sopt.sopkathon.domain.briefing.service;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.Set;

@Component
public class BriefingPersonalizer {

    private static final int JONGSEONG_COUNT = 28;
    private static final Set<String> COMPOUND_SURNAMES = Set.of(
            "남궁", "황보", "제갈", "선우", "독고", "서문", "사공"
    );
    private static final String CHILD_NAME_PLACEHOLDER = "{childName}";
    private static final String DEFAULT_DISPLAY_NAME = "아이";

    // 메서드 조합
    public String personalize(String content, String fullName) {

        if (!content.contains(CHILD_NAME_PLACEHOLDER)) {
            return content;
        }

        String displayName = StringUtils.hasText(fullName)
                ? createDisplayName(extractGivenName(fullName))
                : DEFAULT_DISPLAY_NAME;

        return content.replace(CHILD_NAME_PLACEHOLDER, displayName);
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
}
