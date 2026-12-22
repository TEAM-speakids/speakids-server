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

    @ParameterizedTest
    @CsvSource({
            "김하윤, 은, 하윤이는",
            "김하윤, 이, 하윤이가",
            "김하윤, 을, 하윤이를",
            "김하윤, 과, 하윤이와",
            "김하윤, 이는, 하윤이는",
            "김하윤, 이가, 하윤이가",
            "김하윤, 이를, 하윤이를",
            "김하윤, 이와, 하윤이와",
            "김하윤, 은(는), 하윤이는",
            "김하윤, 이(가), 하윤이가",
            "이서아, 은, 서아는",
            "이서아, 을, 서아를"
    })
    void 잘못된_조사를_아동_호칭에_맞게_보정한다(
            String fullName, String particle, String expected) {

        String result = personalizer.personalize(PLACEHOLDER + particle, fullName);

        assertThat(result).isEqualTo(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{childname}",
            "{child_name}",
            "{{childName}}",
            "{ChildName}",
            "{records}",
            "{contents}",
            "{instructions}",
            "{childName",
            "childName}"
    })
    void 잘못된_자리표시자가_남아있으면_예외가_발생한다(String content) {
        GeneralException exception = assertThrows(GeneralException.class,
                () -> personalizer.personalize(content, "김하윤"));

        assertThat(exception.getErrorCode())
                .isEqualTo(BriefingErrorCode.AI_RESPONSE_FAILED);
    }

    @Test
    void 여러_자리표시자의_조사를_각각_보정한다() {
        String content = PLACEHOLDER + "은 오늘 즐겁게 놀았어요. "
                + PLACEHOLDER + "이 점심도 잘 먹었어요.";

        String result = personalizer.personalize(content, "김하윤");

        assertThat(result)
                .isEqualTo("하윤이는 오늘 즐겁게 놀았어요. 하윤이가 점심도 잘 먹었어요.");
    }

    @Test
    void 이미_올바른_조사는_그대로_유지한다() {
        String content = PLACEHOLDER + "는 " + PLACEHOLDER + "의 장난감을 정리했어요.";

        String result = personalizer.personalize(content, "김하윤");

        assertThat(result).isEqualTo("하윤이는 하윤이의 장난감을 정리했어요.");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "하고",
            "에게서",
            "한테서",
            "처럼",
            "까지",
            "께서",
            "조차",
            "마저"
    })
    void 다양한_조사가_붙은_외자를_마스킹한다(String particle) {
        String content = "준" + particle + " 함께했어요.";

        String result = personalizer.mask(content, "김준");

        assertThat(result).isEqualTo(PLACEHOLDER + particle + " 함께했어요.");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "우리준하고",
            "우리준에게서",
            "우리준한테도",
            "우리준이하고",
            "우리준까지도"
    })
    void 붙여쓴_외자와_복합_조사가_남으면_마스킹에_실패한다(String content) {
        GeneralException exception = assertThrows(GeneralException.class,
                () -> personalizer.mask(content, "김준"));

        assertThat(exception.getErrorCode())
                .isEqualTo(BriefingErrorCode.BRIEFING_MASKING_FAILED);
    }
}
