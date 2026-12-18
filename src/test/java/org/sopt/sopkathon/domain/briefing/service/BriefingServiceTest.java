package org.sopt.sopkathon.domain.briefing.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.sopt.sopkathon.domain.briefing.code.BriefingErrorCode;
import org.sopt.sopkathon.domain.briefing.domain.Briefing;
import org.sopt.sopkathon.domain.briefing.dto.request.BriefingCreateRequest;
import org.sopt.sopkathon.domain.briefing.dto.request.BriefingRefineRequest;
import org.sopt.sopkathon.domain.briefing.dto.response.BriefingContentResponse;
import org.sopt.sopkathon.domain.briefing.repository.BriefingQueryRepository;
import org.sopt.sopkathon.domain.briefing.repository.BriefingRepository;
import org.sopt.sopkathon.domain.gemini.service.GeminiService;
import org.sopt.sopkathon.domain.kid.domain.Kid;
import org.sopt.sopkathon.domain.kid.repository.KidRepository;
import org.sopt.sopkathon.domain.kid.repository.MemberKidRepository;
import org.sopt.sopkathon.domain.kid.repository.ParentRepository;
import org.sopt.sopkathon.domain.member.repository.MemberRepository;
import org.sopt.sopkathon.domain.record.domain.Record;
import org.sopt.sopkathon.domain.record.repository.RecordRepository;
import org.sopt.sopkathon.global.exception.GeneralException;
import org.sopt.sopkathon.support.fixture.KidFixture;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;
import static org.sopt.sopkathon.support.fixture.KidFixture.KID_ID;
import static org.sopt.sopkathon.support.fixture.MemberFixture.MEMBER_ID;

@ExtendWith(MockitoExtension.class)
class BriefingServiceTest {

    private static final Long BRIEFING_ID = 1L;
    private static final LocalDate DATE = LocalDate.of(2026, 12, 18);

    private static final String FULL_NAME = "김하윤";
    private static final String DISPLAY_NAME = "하윤이";
    private static final String PLACEHOLDER = "{childName}";
    private static final String CATEGORY = "놀이";

    private static final String CONTENT = DISPLAY_NAME + "는 오늘 즐겁게 놀았어요.";
    private static final String MASKED_CONTENT = PLACEHOLDER + "는 오늘 즐겁게 놀았어요.";

    private static final String INSTRUCTION = DISPLAY_NAME + "의 활동을 강조해 주세요.";
    private static final String MASKED_INSTRUCTION = PLACEHOLDER + "의 활동을 강조해 주세요.";

    private static final String REFINED_CONTENT = DISPLAY_NAME + "는 친구들과 즐겁게 놀았어요.";
    private static final String MASKED_REFINED_CONTENT = PLACEHOLDER + "는 친구들과 즐겁게 놀았어요.";

    private static final String UNMASKED_CONTENT = "우리" + CONTENT;

    private final Kid kid = KidFixture.kid(KID_ID, FULL_NAME);
    private final BriefingCreateRequest createRequest = new BriefingCreateRequest(KID_ID, DATE);

    @InjectMocks
    private BriefingService briefingService;

    @Mock
    private BriefingQueryRepository briefingQueryRepository;

    @Mock
    private BriefingRepository briefingRepository;

    @Mock
    private KidRepository kidRepository;

    @Mock
    private ParentRepository parentRepository;

    @Mock
    private MemberRepository memberRepository;

    @Mock
    private MemberKidRepository memberKidRepository;

    @Mock
    private RecordRepository recordRepository;

    @Mock
    private GeminiService geminiService;

    @Mock
    private Clock clock;

    @Spy
    private BriefingPersonalizer briefingPersonalizer = new BriefingPersonalizer();

    @Test
    void 브리핑_생성_시_아동_이름을_개인화하여_저장한다() {
        // given
        givenCreateBriefing();
        when(briefingRepository.findByKidIdAndBriefingDate(KID_ID, DATE))
                .thenReturn(Optional.empty());
        when(briefingRepository.save(any(Briefing.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        // when
        BriefingContentResponse result = briefingService.createBriefing(MEMBER_ID, createRequest);

        // then
        assertThat(result.content()).isEqualTo(CONTENT);

        verify(briefingRepository).save(argThat(briefing ->
                CONTENT.equals(briefing.getContent())
                        && DATE.equals(briefing.getBriefingDate())
                        && kid == briefing.getKid()
        ));
    }

    @Test
    void 기존_브리핑이_있으면_개인화된_내용으로_덮어쓴다() {
        // given
        givenCreateBriefing();
        Briefing briefing = createBriefing("기존 브리핑");

        when(briefingRepository.findByKidIdAndBriefingDate(KID_ID, DATE))
                .thenReturn(Optional.of(briefing));

        // when
        briefingService.createBriefing(MEMBER_ID, createRequest);

        // then
        assertThat(briefing.getContent()).isEqualTo(CONTENT);
        verify(briefingRepository, never()).save(any(Briefing.class));
    }

    @Test
    void 돌봄_기록이_없으면_브리핑_생성에_실패한다() {
        // given
        givenAssignedKid();
        givenCareRecords(List.of());

        // when & then
        assertBriefingException(BriefingErrorCode.NO_CARE_RECORDS,
                () -> briefingService.createBriefing(MEMBER_ID, createRequest));

        verifyNoInteractions(geminiService);
    }

    @Test
    void 담당하지_않는_아동의_브리핑_생성에_실패한다() {
        // given
        when(memberKidRepository.existsByMemberIdAndKidId(MEMBER_ID, KID_ID))
                .thenReturn(false);

        // when & then
        assertBriefingException(BriefingErrorCode.KID_NOT_FOUND_OR_NOT_ASSIGNED,
                () -> briefingService.createBriefing(MEMBER_ID, createRequest));

        verifyNoInteractions(geminiService);
    }

    @Test
    void 다듬기_시_본문과_수정요청을_마스킹하고_응답을_개인화한다() {
        // given
        Briefing briefing = givenExistingBriefing(CONTENT);

        when(geminiService.refine(MASKED_CONTENT, MASKED_INSTRUCTION))
                .thenReturn(MASKED_REFINED_CONTENT);

        // when
        BriefingContentResponse result = refineBriefing(INSTRUCTION);

        // then
        verify(geminiService).refine(MASKED_CONTENT, MASKED_INSTRUCTION);

        assertThat(result.content()).isEqualTo(REFINED_CONTENT);
        assertThat(briefing.getContent()).isEqualTo(REFINED_CONTENT);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void 본문_또는_수정요청_마스킹_실패_시_Gemini를_호출하지_않는다(boolean invalidContent) {
        // given
        String content = invalidContent ? UNMASKED_CONTENT : CONTENT;
        String instruction = invalidContent ? INSTRUCTION : UNMASKED_CONTENT;

        Briefing briefing = givenExistingBriefing(content);

        // when & then
        assertBriefingException(BriefingErrorCode.BRIEFING_MASKING_FAILED,
                () -> refineBriefing(instruction));

        assertThat(briefing.getContent()).isEqualTo(content);
        verifyNoInteractions(geminiService);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = " ")
    void AI_응답이_비어있으면_브리핑_다듬기에_실패한다(String aiResponse) {
        // given
        Briefing briefing = givenExistingBriefing(CONTENT);

        when(geminiService.refine(MASKED_CONTENT, MASKED_INSTRUCTION))
                .thenReturn(aiResponse);

        // when & then
        assertRefineFailed(briefing);
    }

    @Test
    void Gemini_호출_실패_시_AI_응답_실패_예외로_변환한다() {
        // given
        Briefing briefing = givenExistingBriefing(CONTENT);

        when(geminiService.refine(MASKED_CONTENT, MASKED_INSTRUCTION))
                .thenThrow(new RuntimeException());

        // when & then
        assertRefineFailed(briefing);
    }

    @Test
    void 존재하지_않는_브리핑은_다듬을_수_없다() {
        // given
        when(briefingRepository.findById(BRIEFING_ID))
                .thenReturn(Optional.empty());

        // when & then
        assertBriefingException(BriefingErrorCode.BRIEFING_NOT_FOUND,
                () -> refineBriefing(INSTRUCTION));

        verifyNoInteractions(geminiService);
    }

    // 브리핑 생성 공통 설정
    private void givenCreateBriefing() {
        givenAssignedKid();

        Record record = Record.builder()
                .kid(kid)
                .category(CATEGORY)
                .recordedAt(DATE.atTime(10, 0))
                .build();

        givenCareRecords(List.of(record));

        when(geminiService.ask(anyString())).thenReturn(MASKED_CONTENT);
    }

    // 담당 아동 조회 설정
    private void givenAssignedKid() {
        givenAssignment();

        when(kidRepository.findByIdAndDeletedAtIsNull(KID_ID))
                .thenReturn(Optional.of(kid));
    }

    // 담당 여부 설정
    private void givenAssignment() {
        when(memberKidRepository.existsByMemberIdAndKidId(MEMBER_ID, KID_ID))
                .thenReturn(true);
    }

    // 돌봄 기록 조회 설정
    private void givenCareRecords(List<Record> records) {
        when(recordRepository
                .findByKid_IdAndRecordedAtGreaterThanEqualAndRecordedAtLessThanOrderByRecordedAtAsc(
                        KID_ID, DATE.atStartOfDay(), DATE.plusDays(1).atStartOfDay()))
                .thenReturn(records);
    }

    // 기존 브리핑 조회 설정
    private Briefing givenExistingBriefing(String content) {
        Briefing briefing = createBriefing(content);

        givenAssignment();

        when(briefingRepository.findById(BRIEFING_ID))
                .thenReturn(Optional.of(briefing));

        return briefing;
    }

    // 브리핑 테스트 객체 생성
    private Briefing createBriefing(String content) {
        return Briefing.builder()
                .kid(kid)
                .briefingDate(DATE)
                .content(content)
                .build();
    }

    // 브리핑 다듬기 요청
    private BriefingContentResponse refineBriefing(String instruction) {
        return briefingService.refineBriefing(
                MEMBER_ID, BRIEFING_ID, new BriefingRefineRequest(instruction));
    }

    // AI 다듬기 실패 시 기존 브리핑 유지 검증
    private void assertRefineFailed(Briefing briefing) {
        assertBriefingException(BriefingErrorCode.AI_RESPONSE_FAILED,
                () -> refineBriefing(INSTRUCTION));

        assertThat(briefing.getContent()).isEqualTo(CONTENT);
    }

    // 공통 예외 코드 검증
    private void assertBriefingException(BriefingErrorCode errorCode, Executable executable) {
        GeneralException exception = assertThrows(GeneralException.class, executable);

        assertThat(exception.getErrorCode()).isEqualTo(errorCode);
    }
}
