package org.sopt.sopkathon.domain.gemini.service;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.google.genai.GoogleGenAiChatModel;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.core.io.ClassPathResource;

import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GeminiServiceTest {

    private static final String CHILD_NAME_PLACEHOLDER = "{childName}";
    private static final String RECORDS_PLACEHOLDER = "{records}";
    private static final String CONTENTS_PLACEHOLDER = "{contents}";
    private static final String INSTRUCTIONS_PLACEHOLDER = "{instructions}";

    private static final String RECORDS = "10:00 놀이\n12:00 식사";
    private static final String CONTENTS = CHILD_NAME_PLACEHOLDER + "는 즐겁게 놀았어요.";
    private static final String INSTRUCTIONS = "조금 더 따뜻한 말투로 수정해 주세요.";
    private static final String AI_RESPONSE = CHILD_NAME_PLACEHOLDER + "는 즐거운 하루를 보냈어요.";

    private static String summaryPrompt;
    private static String refinePrompt;

    @Mock
    private GoogleGenAiChatModel chatModel;

    private GeminiService geminiService;

    @BeforeAll
    static void loadPrompts() {
        YamlPropertiesFactoryBean yaml = new YamlPropertiesFactoryBean();
        yaml.setResources(new ClassPathResource("application.yml"));

        Properties properties = yaml.getObject();

        assertThat(properties).isNotNull();

        summaryPrompt = properties.getProperty("app.gemini.summary-prompt");
        refinePrompt = properties.getProperty("app.gemini.refine-prompt");

        assertThat(summaryPrompt).isNotBlank();
        assertThat(refinePrompt).isNotBlank();
    }

    @BeforeEach
    void setUp() {
        geminiService = new GeminiService(chatModel, summaryPrompt, refinePrompt);
    }

    @Test
    void 브리핑_생성_시_돌봄_기록을_치환한다() {
        // given
        givenAiResponse();

        // when
        String result = geminiService.ask(RECORDS);

        // then
        String prompt = capturePrompt();

        assertThat(prompt)
                .containsOnlyOnce(RECORDS)
                .contains(CHILD_NAME_PLACEHOLDER)
                .doesNotContain(RECORDS_PLACEHOLDER);

        assertThat(result).isEqualTo(AI_RESPONSE);
    }

    @Test
    void 브리핑_생성_시_돌봄_기록_섹션이_중복되지_않는다() {
        // given
        givenAiResponse();

        // when
        geminiService.ask(RECORDS);

        // then
        assertThat(capturePrompt()).containsOnlyOnce("[돌봄 기록]");
    }

    @Test
    void 브리핑_다듬기_시_기존_본문과_수정요청을_치환한다() {
        // given
        givenAiResponse();

        // when
        String result = geminiService.refine(CONTENTS, INSTRUCTIONS);

        // then
        String prompt = capturePrompt();

        assertThat(prompt)
                .containsOnlyOnce(CONTENTS)
                .containsOnlyOnce(INSTRUCTIONS)
                .doesNotContain(CONTENTS_PLACEHOLDER, INSTRUCTIONS_PLACEHOLDER)
                .isEqualTo(refinePrompt
                        .replace(CONTENTS_PLACEHOLDER, CONTENTS)
                        .replace(INSTRUCTIONS_PLACEHOLDER, INSTRUCTIONS));

        assertThat(result).isEqualTo(AI_RESPONSE);
    }

    @Test
    void 다듬기_시_수정요청에_포함된_아동_자리표시자를_유지한다() {
        // given
        givenAiResponse();
        String instruction = CHILD_NAME_PLACEHOLDER + "의 활동을 강조해 주세요.";

        // when
        geminiService.refine(CONTENTS, instruction);

        // then
        assertThat(capturePrompt())
                .contains(CONTENTS, instruction);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "식사량 80%",
            "수유량 120ml (2회)",
            "오전 놀이\n오후 낮잠",
            "기분이 좋았어요! 😊",
            "특수문자 $100"
    })
    void 특수문자가_포함된_돌봄_기록도_그대로_유지한다(String records) {
        // given
        givenAiResponse();

        // when
        geminiService.ask(records);

        // then
        assertThat(capturePrompt())
                .containsOnlyOnce(records)
                .doesNotContain(RECORDS_PLACEHOLDER);
    }

    @Test
    void 브리핑_생성_중_AI_호출_실패_시_예외를_전파한다() {
        // given
        RuntimeException exception = givenAiFailure();

        // when
        RuntimeException result = assertThrows(RuntimeException.class,
                () -> geminiService.ask(RECORDS));

        // then
        assertThat(result).isSameAs(exception);
    }

    @Test
    void 브리핑_다듬기_중_AI_호출_실패_시_예외를_전파한다() {
        // given
        RuntimeException exception = givenAiFailure();

        // when
        RuntimeException result = assertThrows(RuntimeException.class,
                () -> geminiService.refine(CONTENTS, INSTRUCTIONS));

        // then
        assertThat(result).isSameAs(exception);
    }

    @Test
    void 돌봄_기록에_동일한_자리표시자가_있어도_재귀_치환하지_않는다() {
        // given
        givenAiResponse();
        String records = RECORDS_PLACEHOLDER + "를 그대로 유지";

        // when
        geminiService.ask(records);

        // then
        assertThat(capturePrompt()).containsOnlyOnce(records);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            CONTENTS_PLACEHOLDER,
            INSTRUCTIONS_PLACEHOLDER,
            CHILD_NAME_PLACEHOLDER,
            RECORDS_PLACEHOLDER
    })
    void 수정요청에_포함된_자리표시자를_재귀_치환하지_않는다(String placeholder) {
        // given
        givenAiResponse();
        String instruction = placeholder + "라는 문구를 삭제해 주세요.";

        // when
        geminiService.refine(CONTENTS, instruction);

        // then
        assertThat(capturePrompt())
                .containsOnlyOnce(instruction)
                .containsOnlyOnce(CONTENTS);
    }

    @Test
    void 기존_본문에_포함된_수정요청_자리표시자를_그대로_유지한다() {
        // given
        givenAiResponse();
        String contents = CONTENTS + " " + INSTRUCTIONS_PLACEHOLDER;

        // when
        geminiService.refine(contents, INSTRUCTIONS);

        // then
        assertThat(capturePrompt())
                .containsOnlyOnce(contents)
                .containsOnlyOnce(INSTRUCTIONS);
    }

    // Gemini 정상 응답 설정
    private void givenAiResponse() {
        when(chatModel.call(anyString())).thenReturn(AI_RESPONSE);
    }

    // Gemini 호출 실패 설정
    private RuntimeException givenAiFailure() {
        RuntimeException exception = new RuntimeException();
        when(chatModel.call(anyString())).thenThrow(exception);

        return exception;
    }

    // Gemini에 전달된 실제 프롬프트 추출
    private String capturePrompt() {
        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(chatModel).call(captor.capture());

        return captor.getValue();
    }
}
