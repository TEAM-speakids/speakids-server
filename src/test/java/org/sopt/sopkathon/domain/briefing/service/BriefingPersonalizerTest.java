package org.sopt.sopkathon.domain.briefing.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.sopt.sopkathon.domain.briefing.code.BriefingErrorCode;
import org.sopt.sopkathon.global.exception.GeneralException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BriefingPersonalizerTest {

    private static final String PLACEHOLDER = "{childName}";
    private final BriefingPersonalizer personalizer = new BriefingPersonalizer();

    @ParameterizedTest
    @CsvSource({
            "김하윤, 하윤이",
            "이서아, 서아",
            "김준, 준이",
            "남궁지우, 지우",
            "준, 준이"
    })
    void 아동_호칭_치환(String fullName, String expected) {
        assertThat(personalizer.personalize(PLACEHOLDER, fullName))
                .isEqualTo(expected);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = " ")
    void 이름이_없으면_기본_호칭_사용(String fullName) {
        assertThat(personalizer.personalize(PLACEHOLDER, fullName))
                .isEqualTo("아이");
    }

    @Test
    void 자리표시자가_없으면_원문_반환() {
        String content = "오늘은 즐겁게 놀았어요.";

        assertThat(personalizer.personalize(content, null))
                .isEqualTo(content);
    }

    @ParameterizedTest
    @CsvSource({
            "김하윤, 김하윤",
            "김하윤, 하윤",
            "김하윤, 하윤이",
            "이서아, 서아",
            "남궁지우, 지우"
    })
    void 아동_이름_마스킹(String fullName, String name) {
        assertThat(personalizer.mask(name, fullName))
                .isEqualTo(PLACEHOLDER);
    }

    @ParameterizedTest
    @CsvSource({
            "김하윤, 하윤이는 오늘 즐겁게 놀았어요.",
            "이서아, 서아가 점심을 먹었어요.",
            "김준, 준이는 낮잠 준비를 했어요."
    })
    void 마스킹_후_개인화하면_원문_복원(String fullName, String content) {
        String masked = personalizer.mask(content, fullName);

        assertThat(masked).contains(PLACEHOLDER);
        assertThat(personalizer.personalize(masked, fullName))
                .isEqualTo(content);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = " ")
    void 이름이_없으면_마스킹_실패(String fullName) {
        GeneralException exception = assertThrows(GeneralException.class,
                () -> personalizer.mask("브리핑 본문", fullName));

        assertThat(exception.getErrorCode())
                .isEqualTo(BriefingErrorCode.BRIEFING_MASKING_FAILED);
    }

    @ParameterizedTest
    @CsvSource({
            "김준, 우리준이는 오늘 즐겁게 놀았어요.",
            "이봄, 우리봄이가 점심을 먹었어요.",
            "박별, 우리별이는 낮잠을 잤어요.",
            "김준, 우리준 오늘 즐겁게 놀았어요.",
            "이봄, 우리봄 오늘 점심을 먹었어요.",
            "박별, 우리별 오늘 낮잠을 잤어요."
    })
    void 마스킹_후_이름이_남아있으면_예외_발생(String fullName, String content) {
        GeneralException exception = assertThrows(GeneralException.class,
                () -> personalizer.mask(content, fullName));

        assertThat(exception.getErrorCode())
                .isEqualTo(BriefingErrorCode.BRIEFING_MASKING_FAILED);
    }

    @ParameterizedTest
    @CsvSource({
            "김준, 낮잠 준비를 했어요.",
            "김준, 기준에 맞게 작성해 주세요.",
            "이봄, 봄날처럼 따뜻했어요."
    })
    void 일반_단어의_일부인_외자는_유지한다(String fullName, String content) {
        assertThat(personalizer.mask(content, fullName))
                .isEqualTo(content);
    }

    @ParameterizedTest
    @CsvSource({
            "김준, 선생님이 준 과일을 먹었어요.",
            "이봄, 따뜻한 봄 날씨를 즐겼어요.",
            "박별, 밤하늘의 별 이야기를 들었어요."
    })
    void 모호한_외자가_포함되면_마스킹_실패(String fullName, String content) {
        GeneralException exception = assertThrows(GeneralException.class,
                () -> personalizer.mask(content, fullName));

        assertThat(exception.getErrorCode())
                .isEqualTo(BriefingErrorCode.BRIEFING_MASKING_FAILED);
    }
}
