# Omnime showcase

Omnime 서버 코드 중 일부를 골라 보여 주는 저장소입니다. 원본 저장소 전체가 아니므로 이 저장소만으로는 빌드되지 않습니다.

## 1. 도구 기반 멀티 에이전트 구조

캘린더 앱의 AI 비서가 사용자의 말을 받아 일정을 찾아보고 만들고 바꿉니다. 안내 에이전트가 말을 받아 일정·모임 같은 전문 에이전트에게 맡기고,
각 에이전트는 허락된 도구만 부를 수 있습니다. 모델은 무엇을 할지 판단만 하고, 도구 실행·권한 검사·반복 상한은 서버 코드가 맡습니다.

| 역할 | 파일 | 하는 일 |
|---|---|---|
| 에이전트 정의 | `domain/assistant/AgentDefinition.java` | 지시문 키, 쓸 수 있는 도구 이름, 상한(반복·도구 호출·결과 길이) |
| 운영 에이전트 목록 | `app/api/.../AssistantAgents.java` | 안내·일정·모임·분석·메신저. 에이전트마다 도구 묶음이 다름 |
| 반복 | `domain/assistant/AgentRunner.java` | 모델 호출 → 도구 실행 → 결과를 붙여 다시 호출. 상한에 닿으면 도구 없이 말로 한 번 더 |
| 관문 | `domain/assistant/tool/ToolGate.java` | 모든 도구 호출이 지나는 한 곳. 허락된 도구·입력 모양·참조·결과 거르기를 강제 |
| 맡기기 | `domain/assistant/tool/AskAgentTool.java` | 오케스트레이터가 전문 에이전트를 도구로 부름. 한 겹까지만 |
| 앞문 | `domain/.../conversation/TurnRouter.java`, `app/api/.../JevTurnRouter.java` | 싼 판정 모델로 턴을 바로 전문 에이전트에 보내 오케스트레이터 한 겹을 건너뜀 |
| 도구 예시 | `app/api/.../ListSchedulesTool.java` | 앱 화면이 쓰는 유스케이스를 같은 권한 검사로 호출 |
| 모델 어댑터 | `infrastructure/ai/OpenAiCompatibleAgentModel.java`, `FallbackAgentModel.java` | OpenAI 호환 `tools`/`tool_calls` 형식으로 변환, 주 제공자 실패 시 보조로 |

## 2. Redis 큐 기반 비동기 처리

사진·글·메신저 메시지를 AI로 해석하는 일은 시간이 오래 걸려 요청 안에서 끝내지 않습니다. API는 작업을 DB에 저장하고 Redis 큐에 실은 뒤 바로 응답하고,
워커가 큐에서 꺼내 처리한 결과를 SSE와 푸시로 알립니다. 큐에서 작업을 잃어도 DB에 남은 작업 상태로 복구합니다.

| 역할 | 파일 | 하는 일 |
|---|---|---|
| 큐 포트 | `domain/interpretation/.../job/InterpretationJobQueue.java`, `domain/integration/.../message/MessageScreeningQueue.java` | 해석 작업·메신저 메시지 선별 큐 |
| Redis 구현 | `infrastructure/redis/Redis*Queue.java`, `*Payload.java` | `LPUSH` / `BRPOP` 리스트 큐. 큐마다 키를 나눔 |
| 결과 발행·구독 | `infrastructure/redis/RedisInterpretationEventPublisher.java`, `RedisInterpretationEventSubscriber.java` | 해석 결과를 Redis Pub/Sub로 알림 |
| 넣기 | `EnqueueInterpretation.java`, `ReceiveIntegrationMessage.java` | DB에 먼저 저장하고 그다음 큐에 실음 |
| 처리 | `RunInterpretationJob.java`, `RetryInterpretationJob.java` | `PENDING → RUNNING` 선점으로 한 번만 처리, 결과에 따라 상태 기록 |
| 복구 | `SweepInterpretationJobs.java` | 오래 멈춘 작업을 다시 싣거나 실패로 고정. Redis가 사라져도 DB 상태로 복구 |
| 상태 | `InterpretationJob.java`, `InterpretationJobStatus.java` | 작업 상태가 기준(큐가 아니라 DB) |
| 워커 | `app/api/.../worker/InterpretationWorker.java`, `MessageScreeningWorker.java` | 큐를 비우는 루프와 복구 주기 작업 |
| 결과 알림 | `app/api/.../controller/EventStreamController.java`, `UserEventStreams.java`, `worker/InterpretationResultPushNotifier.java` | 사용자별 SSE와 완료 푸시 |
