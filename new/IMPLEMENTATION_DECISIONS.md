# BBNickNames 구현 고정 결정

이 문서는 구현자가 중간에 흔들리기 쉬운 선택지를 미리 고정하기 위한 기준이다.

설치와 지원 버전은 [멀티버전 배포 안내](COMPATIBILITY.md), 외부 API는 [API 사용 안내](API_USAGE.md), 실제 게임 검증은 [런타임 체크리스트](RUNTIME_TEST_CHECKLIST.md)에 정리한다.

## 1. 산출물과 모듈

확정:

- 1차 산출물은 `server-plugin`과 `client-fabric`이다.
- `common`은 1차 구현부터 만든다.
- Fabric 전용 서버용 `server-fabric`도 별도 JAR로 빌드한다. 설치, 설정, Paper 데이터 이전 방법은 [Fabric 서버 모드 안내](server-fabric/README.md)에 정리한다.

권장 구조:

```text
BBNickNames/
└─ new/
   ├─ common/
   ├─ server-plugin/
   ├─ client-fabric/
   └─ server-fabric/
```

작업 루트:

```text
BBNickNames/new
```

규칙:

- 소스와 Gradle 프로젝트는 `BBNickNames/new`에 둔다.
- 프로젝트 루트의 `dist/`에 플랫폼별 통합 JAR 3개를 생성한다.

빌드 모듈:

```text
new/
├─ common/
├─ server-plugin/
├─ client-fabric/
└─ server-fabric/
```

금지:

- `common`에서 Bukkit/Paper API 참조 금지
- `common`에서 Fabric API 참조 금지
- `common`에서 Minecraft client/server class 참조 금지
- Paper 서버 구현과 Fabric 서버 구현의 직접 참조 금지

## 2. 기준 버전

확정:

- 첫 구현과 실제 검증 기준은 `1.21.11`이다.
- 장기 목표는 `1.16.x`부터 최신까지다.
- 하위 버전 지원 때문에 1차 구현 구조를 과하게 복잡하게 만들지 않는다.
- 하위 버전은 `1.21.11` 안정화 후 adapter/source set으로 확장한다.
- 1.20.1~26.3 정식 릴리스의 플랫폼별 빌드 방법과 확인 상태는 [Minecraft 버전별 빌드](COMPATIBILITY.md)에서 관리한다.

버전별 원칙:

- 서버 플러그인은 가능한 Paper API 공통 범위로 유지한다.
- 클라이언트 렌더러는 버전별 Minecraft/Fabric API 차이를 adapter로 격리한다.
- 런처 manifest에서 Minecraft version별 client mod artifact를 선택 배포한다.
- 1.20.1~26.3 배포에서는 버전별 어댑터를 빌드하고 플랫폼별 통합 JAR 3개에 묶는다. 설치 파일과 버전 선택 방식은 [멀티버전 배포 안내](COMPATIBILITY.md)에 정리한다.

## 3. Java와 빌드 기준

확정:

- 1차 구현 언어는 Java로 통일한다.
- 첫 구현의 Java toolchain은 Java 21이다.
- 첫 구현은 `1.21.11` 기준 Java 버전에 맞춘다.
- `common`은 가능한 낮은 Java target으로 유지하되, 1차 빌드가 막히면 `1.21.11` 기준을 우선한다.
- 클라이언트 버전별 JAR는 각 Minecraft/Fabric target에 맞춰 별도 빌드한다.
- 서버 플러그인 JAR와 클라이언트 모드 JAR는 별도 산출물이다.
- Fabric `1.21.11` 클라이언트 모드는 Mojang mappings를 우선 사용한다.

금지:

- `common`에 platform별 dependency를 넣어서 빌드를 단순화하지 않는다.
- 하위 버전 호환을 이유로 1차 구현 검증을 건너뛰지 않는다.

## 4. 서버와 클라이언트 책임

서버 책임:

- UUID 기준 profile 저장
- 닉네임 raw 입력 검증
- 중복 검사
- 권한 검사
- 명령어 처리
- NPC GUI submit 최종 검증
- chat/tab 이름 적용
- 외부 API 제공
- mod handshake와 nickname sync

클라이언트 책임:

- 서버 handshake
- 서버에서 받은 nickname render state cache
- 머리 위 닉네임 렌더링
- 색상/애니메이션 프레임 렌더링
- NPC GUI 표시와 입력 전송

금지:

- 클라이언트가 닉네임 검증의 최종 권한을 갖지 않는다.
- 클라이언트가 저장 성공 여부를 자체 판단하지 않는다.
- 서버가 머리 위 이름표를 `TextDisplay`로 생성하지 않는다.
- 클라이언트가 서버 render state 없이 Minecraft 기본 닉네임을 자체 렌더링하지 않는다.

## 5. 프로토콜 형식

확정:

- plugin message channel은 `bbnicknames:main`이다.
- protocol version은 줄별 nickname/prefix 모드를 전송하는 현재 payload 기준 `7`을 사용한다.
- payload는 `common`의 codec으로 읽고 쓴다.
- Java object serialization은 사용하지 않는다.
- Bukkit `Component` JSON이나 Minecraft 내부 Component 직렬화를 protocol의 기본 형식으로 삼지 않는다.

권장:

- 1차 구현은 명시적 필드 순서를 가진 binary codec을 사용한다.
- 모든 message는 `protocolVersion`, `messageType`, `requestId`, `payloadLength`를 가진다.
- 문자열은 UTF-8로 인코딩한다.
- payload length 상한을 둔다.
- `requestId`는 음수를 허용하지 않는다.
- `payloadLength` mismatch, unknown message type, 음수 `requestId`는 protocol error로 거부한다.
- 알 수 없는 message type은 무시하거나 `ERROR`로 응답하되 서버 오류를 내지 않는다.
- Fabric `CustomPacketPayload` codec은 Bukkit plugin message payload 전체를 raw bytes로 읽고 쓴다.
- Fabric 외부 payload codec에서 `writeByteArray/readByteArray`로 별도 길이 prefix를 붙이지 않는다.
- 내부 message header와 payload length는 `ModMessageCodec`만 해석한다.

이유:

- 1.16~최신 확장 시 JSON library/shading 차이를 줄인다.
- 서버 플러그인, 클라모드, 향후 서버모드가 같은 codec을 공유할 수 있다.
- Minecraft 내부 Component 형식 변화에 protocol이 묶이지 않는다.

## 6. 동기화 모델

확정:

- 서버는 raw nickname만 보내지 않고, 렌더링 가능한 `NicknameRenderState`를 보낸다.
- `NicknameRenderState`는 `common` DTO다.
- 클라이언트는 서버가 보낸 render state를 그대로 표시한다.
- 애니메이션 프레임 계산은 클라이언트가 한다.

`NicknameRenderState` 최소 필드:

- owner UUID
- last known Minecraft name
- overhead enabled
- nickname lines
- prefix lines
- status lines
- color mode
- animation mode
- animation parameters
- default color
- revision

`TextSegment` 최소 필드:

- text
- RGB color 또는 named color
- bold
- italic
- underlined
- strikethrough
- obfuscated

동기화 규칙:

- handshake 완료 후 `SYNC_FULL`
- 변경 성공 후 `SYNC_PLAYER`
- 퇴장 후 `REMOVE_PLAYER`
- reload 후 온라인 mod-capable player에게 `SYNC_FULL`
- client는 player entity가 없어도 state를 잠시 보관할 수 있으나, `REMOVE_PLAYER`를 받으면 제거한다.
- stale update 방지를 위해 player별 `revision`을 비교한다.

Phase 5 payload:

- 전체 동기화는 수신 상태를 교체하는 `SYNC_FULL` 한 건으로 시작한다. 목록이 32KiB 페이로드 한도에 들어가지 않으면 처음 들어가는 플레이어들까지 `SYNC_FULL`에 담고 남은 플레이어를 순서대로 `SYNC_PLAYER`로 보낸다. 빈 목록도 `SYNC_FULL`로 보내 기존 상태를 비운다. 프로토콜 버전과 메시지 형식은 그대로 사용한다.
- `SYNC_PLAYER`는 단일 `NicknameRenderState`를 `NicknameSyncCodec`으로 인코딩한다.
- `REMOVE_PLAYER`는 제거할 owner UUID만 `NicknameSyncCodec`으로 인코딩한다.
- Phase 7 저장소가 붙기 전에는 서버가 실제 Minecraft 이름을 흰색 nickname line으로 만든 기본 render state를 내려준다. 이것은 클라이언트 fallback이 아니라 서버 제공 상태다.

## 7. 텍스트 파서

확정:

- 파서는 `common`에 둔다.
- 서버는 raw 입력을 common parser로 검증하고 render state를 만든다.
- 클라이언트는 raw를 다시 해석하지 않고 render state를 렌더링한다.
- 줄바꿈 escape는 `\n`만 지원한다.
- `/n`은 줄바꿈이 아니다.
- 실제 newline과 carriage return은 입력에서 거부한다.
- 기본 색상은 흰색이다.
- 닉네임, 칭호, 상태 문구의 줄 수 제한은 공통 `max-lines` 하나로 묶지 않는다.
- 기본 줄 수 제한은 닉네임 3줄, 칭호 2줄, 상태 문구 2줄이다.
- 칭호와 닉네임 사이 overhead 결합 문자는 `overhead.prefix-nickname-separator`로 정한다.
- `overhead.prefix-nickname-separator: " "`이면 칭호 마지막 줄과 닉네임 첫 줄을 같은 줄로 합친다.
- `overhead.prefix-nickname-separator: "\\n"`이면 칭호와 닉네임을 별도 줄로 유지한다.

지원:

- legacy `&` 색상/장식
- HEX 색상
- `&r` reset
- 색상 변경 후 기존 장식 유지
- visible length 제한
- max lines 제한
- 실제 newline/carriage return 거부

금지:

- 기본 `§` 입력 허용 금지
- MiniMessage를 기본 입력 문법으로 사용 금지
- 클라이언트 전용 파서로 서버와 다른 결과 생성 금지

## 8. 기본 네임태그 숨김

확정:

- 바닐라 플레이어 네임태그는 서버에서 Scoreboard Team `NAME_TAG_VISIBILITY = NEVER`로 숨긴다.
- 클라이언트 렌더러는 서버가 내려준 `NicknameRenderState`만 그린다.
- 클라이언트 렌더러는 Minecraft 기본 플레이어 이름을 fallback으로 그리지 않는다.
- 서버가 해당 플레이어의 render state를 내려주지 않았으면 클라이언트는 아무 커스텀 이름표도 그리지 않는다.
- Team 이름 기본값은 `bbnick`이다.

잔여 리스크:

- 외부 scoreboard/team 플러그인이 플레이어 team을 강제로 바꾸면 충돌할 수 있다.
- 1차 구현에서는 config로 team 이름을 바꿀 수 있게 하고, 실제 충돌 확인 시 호환 모드를 추가한다.

## 9. Visibility

확정:

```text
visible =
  overhead enabled
  && viewer != owner
  && viewer world == owner world
  && (owner is not spectator || viewer is spectator)
```

정책:

- owner 본인은 자기 머리 위 닉네임을 보지 않는다.
- 일반 플레이어는 관전자 플레이어의 닉네임을 보지 않는다.
- 관전자는 관전자 플레이어의 닉네임을 볼 수 있다.
- 관전자 Avatar는 `isSpectator`와 `isInvisible`이 함께 설정되므로, viewer와 owner가 모두 관전자일 때는 그 기본 투명 상태를 이름표 숨김 사유로 사용하지 않는다. 그 외 invisible 대상은 계속 숨긴다.
- 월드가 다르면 표시하지 않는다.

## 10. 렌더링 기본값

확정:

- 클라이언트 렌더러 vertical offset 기본값은 `0.0`이다.
- 기본 닉네임 색상은 흰색이다.
- 여러 줄은 중앙 정렬한다.
- 배경 박스는 1차 구현 기본값에서 사용하지 않는다.
- 거리별 scale/opacity는 client config로 두되, 서버 profile 저장 대상은 아니다.

권장:

- vanilla name tag와 비슷한 billboard 렌더링을 우선한다.
- `AvatarRenderState.nameTagAttachment`는 이미 머리 위 기준점이므로 테스트 TextDisplay 기준값 `0.75`를 다시 더하지 않는다.
- depth test와 see-through 처리는 vanilla name tag에 최대한 맞춘다.
- 색상/애니메이션은 서버 tick이 아니라 client render tick에서 계산한다.

Phase 6 구현 기준:

- Fabric `1.21.11`의 플레이어 이름표 hook은 `AvatarRenderer.submitNameTag`를 사용한다.
- `bbnicknames.mixins.json`은 `fabric.mod.json`의 `mixins` 항목에 반드시 등록한다.
- 렌더러 mixin은 적용 실패 시 기능이 조용히 빠지지 않도록 required mixin으로 둔다.
- mixin package 안의 class/interface는 일반 runtime 코드에서 직접 참조하지 않는다.
- `AvatarRenderState` bridge interface는 `client.access` 패키지에 둔다.
- `AvatarRenderer.extractRenderState`에서 player UUID를 읽어 `AvatarRenderState` mixin 필드에 보관한다.
- `submitNameTag` 진입 시 vanilla player name tag 제출은 항상 취소한다.
- 서버가 내려준 `NicknameRenderState`가 없으면 custom nickname도 그리지 않는다.
- 기본 Minecraft player name을 클라이언트 fallback으로 사용하지 않는다.
- custom nickname은 vanilla name tag submit 경로를 재사용해 카메라 billboard, 거리 culling, 기본 visibility 흐름을 따른다.
- 줄별 y offset은 아래 줄을 기준으로 위쪽 줄을 10px 간격으로 올린다.
- 거리별 scale/opacity 세부 정책은 아직 미확정이며 Phase 13 또는 client config 단계에서 구현한다.

## 11. 저장

확정:

- 서버 저장 기준 key는 player UUID다.
- `players.yml`은 1차 저장소다.
- 저장 raw 값은 nickname, prefix, status 원문이다.
- parsed token이나 render state는 저장하지 않는다.
- duplicate key는 저장하지 않고 로드 시 재계산한다.
- 저장 profile은 접속 시 `lastKnownMinecraftName`을 갱신한다.
- dirty profile은 주기적으로 저장하고 plugin disable 시 flush한다.
- 저장은 임시 파일에 먼저 쓴 뒤 `players.yml`로 교체한다.
- 저장된 raw가 파싱 실패하면 해당 필드는 무시하거나 기본 이름으로 fallback하고 서버는 계속 동작한다.

저장 실패 정책:

- 저장 실패 시 성공 메시지를 보내지 않는다.
- 저장 실패 시 클라이언트 sync도 보내지 않는다.
- 서버 시작 시 기존 `players.yml` 읽기나 구조 검증에 실패하면 플러그인을 중지한다. 리로드에서 같은 문제가 발생하면 현재 프로필을 유지하고 정상 파일을 다시 읽을 때까지 프로필 쓰기를 차단한다. 비어 있는 저장소는 `players: {}`를 사용한다.
- 서버 종료 시 dirty profile을 flush한다.

`players.yml` 1차 필드:

```yaml
players:
  <uuid>:
    last-known-minecraft-name: Meeor
    nickname: "미오르"
    prefix: null
    status: null
    overhead-enabled: true
    tab-enabled: true
    chat-enabled: true
    color-mode: NONE
    style-color-rgb: null
    animation-mode: NONE
    animation: {}
    revision: 1
```

필드별 줄 수 config:

```yaml
text:
  nickname-max-lines: 3
  prefix-max-lines: 2
  status-max-lines: 2

overhead:
  prefix-nickname-separator: " "
```

금지:

- parsed `NicknameLine` 저장 금지
- Adventure/Minecraft `Component` 저장 금지
- duplicate key 저장 금지
- 클라이언트 렌더링 엔티티 상태 저장 금지

## 12. 명령어와 권한

확정:

- 한국어 명령과 영문 명령을 모두 제공한다.
- 한국어와 영문 하위어를 섞지 않는다.
- 영문은 `title`이 아니라 `prefix`를 사용한다.
- 권한 실패 시 저장과 화면 표시를 변경하지 않는다.
- 명령어는 플레이어 전용이다.
- 명령어 입력은 `NicknameApplicationService`를 통해 검증, 저장, sync 순서로 처리한다.
- 성공 경로는 common parser 검증, profile 변경, `players.yml` 저장, `SYNC_PLAYER` 전송 순서다.
- 저장 실패 시 profile memory 변경을 rollback하고 성공 메시지와 `SYNC_PLAYER`를 보내지 않는다.

기본 명령:

```text
/닉 설정 <닉네임>
/닉 리셋
/닉 확인 <닉네임>
/닉 NPC <소환|제거>
/닉 칭호 <칭호>
/닉 칭호 리셋
/닉 상태 <상태>
/닉 상태 리셋
/nick set <nickname>
/nick reset
/nick lookup <nickname>
/nick npc <spawn|remove>
/nick prefix <prefix>
/nick prefix reset
/nick status <status>
/nick status reset
```

권한:

- `/닉 설정`, `/닉 리셋`, `/nick set`, `/nick reset`: `bbnicknames.set`
- `/닉 칭호`, `/닉 칭호 리셋`, `/nick prefix`, `/nick prefix reset`: `bbnicknames.prefix`
- `/닉 상태`, `/닉 상태 리셋`, `/nick status`, `/nick status reset`: `bbnicknames.status`

라우팅:

- `/닉` label은 한국어 하위어만 받는다.
- `/nick` label은 영문 하위어만 받는다.
- 섞인 하위어는 usage 오류로 처리하고 저장하지 않는다.

## 12.1. Chat과 Tab

확정:

- chat/tab 표시는 overhead 표시와 독립적으로 적용한다.
- Phase 11에서는 chat/tab 표시 이름이 nickname lines만 사용했다.
- Phase 12부터 chat/tab 표시 이름은 prefix + nickname + status를 사용한다.
- chat/tab/자동완성/조회/성공 메시지처럼 한 줄로 변환하는 표시에서는 raw의 `\n` 또는 실제 개행을 설정과 관계없이 항상 공백 한 칸으로 변환한다.
- `tab.line-separator`와 `chat.line-separator`는 더 이상 raw 내부 줄 구분에 사용하지 않고, 칭호·닉네임·상태 영역 사이만 구분한다. 빈 문자열이면 영역끼리는 붙지만 각 영역 내부 `\n`은 한 칸을 유지한다.
- overhead는 실제 여러 줄 렌더링을 유지하므로 이 고정 공백 변환 대상이 아니다.
- `tab.enabled: false`면 `playerListName`을 건드리지 않는다.
- `chat.enabled: false`면 chat renderer를 설정하지 않는다.
- profile의 `tab-enabled`, `chat-enabled`도 각각 별도로 적용한다.
- 비동기 채팅 이벤트에서는 YAML이나 mutable profile 저장소를 조회하지 않는다.
- main thread의 `refresh`가 immutable `NicknameRenderState`를 concurrent cache에 저장하고, `AsyncChatEvent`는 플레이어 UUID로 해당 snapshot만 읽어 전송 시각의 색상을 한 번 계산한다.
- 채팅에 적용된 무지개/움직이는 그라데이션은 전송된 메시지 안에서 더 움직이지 않는다.

기본 config:

```yaml
tab:
  enabled: true
  line-separator: " "

chat:
  enabled: true
  line-separator: " "
```

## 12.2. Prefix와 Status API

확정:

- 칭호는 수동 칭호/API 칭호로 나누지 않고 1종류 값으로 유지한다.
- `/닉 칭호`와 API `setPrefix`는 같은 `prefixRaw`를 수정한다.
- API `clearPrefix`는 같은 `prefixRaw`를 제거한다.
- `getPrefix`와 `getEffectivePrefix`는 현재 정책에서 같은 값을 반환한다.
- API `setPrefix`는 append가 아니라 전체 덮어쓰기다.
- 칭호는 기본 2줄까지 허용하므로 줄바꿈 escape `\n`은 최대 1회가 기본값이다.
- 기존 칭호에 덧붙이려면 caller가 먼저 `getPrefix` 또는 `getEffectivePrefix`로 읽고, 새 전체 raw를 만든 뒤 `setPrefix`로 저장한다.
- 여러 플러그인이 동시에 칭호를 수정하면 마지막 저장이 이긴다.
- 상태 문구는 source slot 구조를 유지한다.
- 외부 source가 nickname raw를 변경하는 API는 제공하지 않는다.
- 상태 문구 외부 source는 자신이 지정한 source key 슬롯만 set/remove 한다.
- `external-sources.remove-on-plugin-disable: true`면 같은 plugin name의 source 슬롯을 plugin disable 시 제거한다.
- plugin disable source 제거는 오프라인 profile의 상태 source까지 포함한다.
- plugin disable source 제거 저장 실패 시 memory 변경도 rollback한다.
- prefix/status도 nickname과 같은 common parser와 제한을 사용한다.
- prefix/status 변경 성공 시 profile 저장, display name refresh, `SYNC_PLAYER` 전송을 수행한다.
- 실패 시 저장, chat/tab, 클라이언트 표시를 변경하지 않는다.
- 모든 Paper API 메서드는 Bukkit 메인 스레드 전용이며, 비동기 호출은 `IllegalStateException`으로 즉시 거부한다.
- 공개 `NicknamePlayerView`는 닉네임/칭호/상태 raw와 effective raw만 제공하며 내부 색상 모드, 애니메이션 모드, 줄 선택 상태는 노출하지 않는다.
- API는 색상/애니메이션/팔레트/줄 선택 변경 기능을 제공하지 않는다. 허용된 raw 쓰기에서 legacy/HEX 코드를 사용할 수 있지만 닉네임/칭호의 직접 색상은 해당 영역 모드가 `none`일 때만 표시된다.
- API raw 쓰기는 기존 닉네임/칭호 모드와 줄별 설정을 초기화하지 않는다.
- UUID 쓰기는 존재 여부를 확인할 수 없는 UUID도 profile로 저장할 수 있으므로 caller가 대상 UUID를 검증한다.
- 명령어/API/NPC/YAML raw의 유효한 `\uXXXX` 또는 `\UXXXX` 6글자 패턴은 검증 전에 실제 UTF-16 code unit으로 변환한다.
- 연속된 surrogate pair escape도 각각 변환해 하나의 Unicode code point로 표현하며, 잘못된 4자리 HEX 패턴은 일반 문자열로 유지한다.
- 변환은 길이 검증, 중복 검사, NPC 금지 문자 검사, 자동완성 표시 정리보다 먼저 적용한다.
- 기존 `players.yml`에서 변환된 profile은 dirty로 표시해 실제 Unicode 문자가 저장되도록 마이그레이션한다.

저장 필드:

```yaml
players:
  <uuid>:
    prefix: ""
    status: ""
    status-sources:
      someplugin: "&aLIVE"
```

## 12.3. 색상 모드와 애니메이션

확정:

- 색상 모드와 애니메이션 모드는 서버 profile 값으로 저장한다.
- 서버는 `color-mode`와 `animation-mode`를 `NicknameRenderState`에 실어 보낸다.
- 서버는 overhead 애니메이션 frame이나 반복 갱신 task를 만들지 않는다. 채팅 전송 시에만 해당 메시지의 고정 frame을 한 번 계산한다.
- 클라이언트 overhead renderer가 render time 기준으로 표시용 line 색을 계산한다.
- 서버가 내려준 원본 `NicknameLine` cache는 변경하지 않는다.
- 정적 색상은 parser가 만든 segment rgb를 그대로 사용한다.
- 색상 없는 닉네임은 parser 기본값인 흰색을 사용한다.
- `GRADIENT`는 클라이언트에서 고정 그라데이션으로 계산한다.
- `RAINBOW`는 클라이언트 render time으로 계속 회전하는 무지개 색상으로 계산한다.
- `ANIMATED_GRADIENT`와 `animation-mode: GRADIENT_SCROLL`은 클라이언트 render time으로 움직이는 그라데이션을 계산한다.
- `animation-mode: RAINBOW`는 클라이언트 render time으로 움직이는 무지개 색상을 계산한다.
- 정적 색상, 고정 그라데이션, 무지개, 움직이는 그라데이션을 포함한 닉네임/칭호의 모든 색상 모드는 chat/tab에도 적용한다.
- tab의 무지개 모드는 움직이지 않는 빨강에서 주황 방향의 그라데이션으로 표시한다.
- tab의 움직이는 그라데이션 모드는 설정된 그라데이션 팔레트를 사용하되 움직이지 않는 고정 그라데이션으로 표시한다.
- chat의 무지개와 움직이는 그라데이션은 메시지 전송 시각의 한 frame을 계산하고 그 메시지에서는 고정한다.
- tab은 접속/설정 변경/API refresh 시에만 다시 계산한다. 주기적 scheduler, 전체 플레이어 반복 갱신, 지속적인 tab packet 전송은 사용하지 않는다.
- 다중 줄은 기존 `NicknameLineLayout`의 같은 line list와 y offset 규칙을 공유한다.
- 각 line의 가로 정렬과 폭 계산은 Minecraft `submitNameTag`의 기본 font width 계산에 맡긴다.
- viewer 없음 또는 표시 대상 없음이면 renderer가 기존처럼 skip한다.

명령:

```text
/nick color <nick|prefix> <none|color|gradient <color1> <color2> [...]>
/nick <nickmode|prefixmode> <none|static|gradient|rainbow|animated_gradient> [lines]
/닉 색상 <닉|칭호> <없음|색상|그라데이션 <색1> <색2> [...]>
/닉 <닉모드|칭호모드> <없음|정적|그라데이션|무지개|움직이는그라데이션> [라인]
```

색상/애니메이션 명령은 정확히 한 개의 mode 인자만 허용한다. 뒤에 불필요한 인자가 있으면 변경하지 않고 사용법을 안내한다.
`color`는 `nick`/`닉` 또는 `prefix`/`칭호` 적용 대상과 `none|static|gradient` 모드를 모두 명시하며 두 영역의 색상과 팔레트를 독립 저장한다.
`none`은 선택한 영역의 색상 override와 애니메이션을 해제하고 해당 raw의 직접 색상/HEX 코드를 사용한다.
`gradient`는 선택한 영역에 2개 이상 8개 이하 색상을 저장한다. 색상 이름과 `#RRGGBB` HEX를 모두 허용한다.
적용 대상이나 색상 모드를 생략한 축약형은 해석하지 않고 명령별 사용법을 표시한다.
`nickmode`와 `prefixmode`는 줄마다 독립된 모드를 저장한다. 한 줄의 모드를 바꿔도 선택하지 않은 줄의 기존 모드는 유지한다.
`nickmode none <lines>`와 `prefixmode none <lines>`는 선택한 줄만 `NONE`으로 바꾼다.
칭호와 닉네임이 같은 화면 줄에 합쳐져도 서버는 두 segment를 분리 전송하고, 클라이언트가 각각의 모드를 적용한 뒤 separator로 조합한다.

권한:

```text
bbnicknames.style
```

## 13. 모드 필수 정책

확정:

- 내 런처 기반 운영이므로 기본값은 모드 필수다.
- 모드 미설치 플레이어는 킥한다.
- 접속 직후 바로 킥하지 않고 최대 30초 동안 1초 간격으로 반복 handshake 검증을 수행한다.
- 정상 handshake 응답을 받으면 반복 검증 신호를 즉시 중지한다.
- handshake 검증 시간 안에 정상 응답이 없으면 킥한다.
- protocol mismatch는 킥한다.
- mod version mismatch는 킥한다.
- 모드 검증은 config에서 비활성화할 수 있다.
- 검증 비활성화 시 킥과 반복 검증 신호를 보내지 않는다.

기본값:

```yaml
client-render:
  required: true

mod-check:
  enabled: true
  action: "kick"
  timeout-ticks: 600
  probe-interval-ticks: 20
  expected-mod-version: "1.0.0"
  kick-message: "전용 클라이언트 모드가 필요합니다. 런처에서 최신 모드 구성을 적용한 뒤 다시 접속해주세요."
  protocol-mismatch-message: "전용 클라이언트 모드의 프로토콜 버전이 서버와 맞지 않습니다. 런처에서 최신 모드 구성을 적용한 뒤 다시 접속해주세요."
  mod-version-mismatch-message: "전용 클라이언트 모드 버전이 서버와 맞지 않습니다. 런처에서 최신 모드 구성을 적용한 뒤 다시 접속해주세요."
```

검증 흐름:

```text
PlayerJoin
-> pending mod check 등록
-> 서버가 HELLO_REQUEST 즉시 전송
-> 20 ticks(1초) 간격으로 HELLO_REQUEST 반복 전송
-> 600 ticks(30초)까지 클라이언트 HELLO가 없으면 실패 처리
-> 클라이언트가 HELLO + mod version payload 응답
-> protocol/mod version 검증
-> 성공 시 반복 검증 task 즉시 중지
-> mod-capable 등록 후 SYNC_FULL
-> 실패 시 configured message로 킥
```

비활성화 흐름:

```text
mod-check.enabled: false
-> pending mod check 등록 안 함
-> 반복 검증 신호 전송 안 함
-> 모드 미응답 킥 안 함
-> 클라이언트가 자발적으로 HELLO를 보내면 mod-capable로 등록 가능
```

버전 규칙:

- 클라이언트는 `HELLO` payload에 Fabric mod metadata version을 보낸다.
- 서버는 `HelloPayloadCodec`으로 `HELLO` payload를 읽는다.
- `expected-mod-version`이 비어 있거나 `*`이면 mod version exact check를 건너뛴다.
- 기본값은 서버와 클라이언트 산출물의 프로젝트 버전 `1.0.0`이다.
- protocol mismatch는 `protocol-mismatch-message`로 킥한다.
- mod version mismatch 또는 invalid HELLO payload는 `mod-version-mismatch-message`로 킥한다.
- missing mod timeout은 `kick-message`로 킥한다.
- 실제 킥 조건은 `client-render.required: true`, `mod-check.enabled: true`, `mod-check.action: "kick"`가 모두 맞을 때다.
- mismatch를 받으면 pending check를 즉시 종료하고, 반복 probe를 더 보내지 않는다.

킥 사유 기본 문구:

```text
전용 클라이언트 모드가 필요합니다. 런처에서 최신 모드 구성을 적용한 뒤 다시 접속해주세요.
```

## 14. NPC/GUI

확정:

- NPC/GUI는 기본 닉네임 렌더링 위에 붙는 확장 기능이다.
- GUI 열기는 NPC 우클릭으로만 제공한다.
- 유저용 GUI 열기 명령어는 제공하지 않는다.
- NPC submit은 서버가 최종 검증한다.
- 성공과 실패 모두 GUI를 닫는다.
- 실패 시 NPC 변경 횟수를 올리지 않는다.
- 성공 시에만 `players.yml`의 `npc-successful-changes`를 올린다.
- 기본 성공 가능 횟수는 `npc-change.max-successful-changes: 1`이다.
- NPC GUI를 통한 닉네임 변경만 일반 유저에게 허용하며 기본 1회 제한을 적용한다. 모든 `/nick`/`/닉` 명령어는 관리자 권한을 요구한다.
- 타인 수정 문법은 `/nick <기능> <player> ...`와 `/닉 <기능> <플레이어> ...`로 통일한다. 구형 `other/대상` 별칭은 작동 확인 후 제거했다.
- 타인 대상은 온라인 플레이어, 기존 BBNickNames profile, 커스텀 닉네임, Mojang 조회로 확인된 Java Edition 계정만 허용한다. 처음 보는 계정명은 Paper의 비동기 profile update로 UUID와 공식 이름을 받은 뒤 실행하며 임의 문자열로 오프라인 profile을 만들지 않는다. 자동완성에는 온라인 플레이어만 노출하고, 커스텀 닉네임이 있는 온라인 플레이어는 그 닉네임만 제안한다.
- `/nick reset <player>`와 `/닉 리셋 <플레이어>`는 온라인/오프라인 플레이어 대상 닉네임 초기화를 지원한다.
- NPC 표시 이름은 `npc.display-name`, NPC 변경 가능 횟수는 `npc-change.max-successful-changes`에서 조정한다.
- NPC GUI는 배경 이미지 외 화면 전체에 검정색 30% 불투명도 dim 패널을 직접 렌더링한다.
- NPC GUI 배경과 위젯 배치는 기존 반응형 계산 크기의 `0.5`배로 표시하며, 입력 글꼴은 Minecraft 기본 크기를 유지한다.
- `/닉 NPC 소환`과 `/nick npc spawn`은 명령 실행자 위치에 Villager 기본 NPC를 만든다.
- `/닉 NPC 소환 <플레이어>`와 `/nick npc spawn <player>`는 Paper 1.21.11 `MANNEQUIN`을 만들고 `ResolvableProfile`의 name에 입력한 Minecraft 플레이어 이름을 넣는다.
- 마네킹 profile 이름은 영문, 숫자, `_`로 구성된 1~16자만 허용하며 잘못된 이름이면 기존 NPC를 제거하지 않고 거부한다.
- NPC 소환 명령의 선택 플레이어 자동완성에는 온라인 플레이어의 실제 Minecraft 이름을 표시한다.
- `/닉 NPC 제거`는 플러그인 PDC marker가 있는 NPC만 제거한다.
- `npcs.yml`에는 NPC 위치, `VILLAGER|MANNEQUIN` 타입, 마네킹 profile 이름을 저장하고 서버 시작 시 같은 모습으로 복구한다. 타입이 없는 기존 파일은 Villager로 복구한다.
- NPC 교체는 새 NPC를 생성하고 `npcs.yml`을 임시 파일로 원자적으로 교체한 뒤 기존 NPC를 제거한다. 저장이 실패하면 새 NPC를 제거하고 기존 NPC를 유지한다. NPC 제거는 비활성 상태가 저장된 뒤에 적용한다.
- NPC 엔티티는 소환/복구 시 `AI=false`, `collidable=false`, `gravity=false`, `silent=true`, `removeWhenFarAway=false`를 적용한다.
- 마네킹에는 추가로 `immovable=true`를 적용한다. `description`은 기본 이름 아래 보조 줄이므로 비우고, Villager와 마찬가지로 일반 `customName`에만 `npc.display-name`을 넣어 한 줄로 표시한다.
- `debug` 기본값은 `false`이며 패킷 송수신, handshake 재시도, 전체/부분 동기화 상세 로그는 `[BBNickNames-Debug]` 접두어와 함께 debug가 켜진 경우에만 출력한다.
- 플러그인 enable 시 이미 접속한 플레이어도 UUID별 단일 handshake 세션을 새로 시작한다. 성공, 퇴장, disable 시 retry와 후속 sync task를 정리한다.
- profile의 `nickname-visible`과 `title-visible`은 누락 시 `true`로 로드한다. nickname 표시 OFF는 원본 Minecraft 이름만 남기고 칭호와 상태를 숨기는 master switch이며, title 표시 OFF는 칭호만 숨기고 닉네임과 상태는 유지한다.
- `*`, `all`, `전체`, `@a`는 표시 명령에서 현재 온라인 플레이어만 뜻한다.
- 명령 구조는 `/nick <기능> [player] ...`만 안내하고 사용한다. 공백 포함 값과 대상 닉네임은 큰따옴표로 묶으며 닫히지 않은 quote는 거부한다.
- 명령 대상 resolver는 기존 profile의 정확한 Minecraft username, 정확한 display nickname, 공백 제거 normalized nickname 순으로 찾고 충돌 시 임의 대상을 선택하지 않는다. 처음 보는 Minecraft username은 Mojang 조회 성공 시에만 UUID 대상으로 사용하며 자동완성에는 온라인 대상만 제안한다.
- 내부 명령의 공백 포함 닉네임 자동완성은 quote를 보존한다. 외부 API `getNicknameSuggestions()`는 온라인 플레이어의 공백 없는 lookup key를 반환한다.
- 이름표 동기화는 viewer의 `canSee(target)`를 확인하고 hide/show 시 해당 viewer에 증분 sync/remove를 보낸다. 투명화 상태는 해제 후 별도 full sync 없이 복구되도록 render state를 유지하며, 클라이언트가 Avatar invisible 상태와 entity lifecycle을 최종 렌더 단계에서 확인한다. 투명화 효과 변경 때는 최신 상태도 증분 동기화한다.
- 클라이언트 이름표 믹스인은 실제 플레이어 Avatar의 기본 이름표만 대체한다. 마네킹 등 플레이어가 아닌 Avatar는 기본 이름표 제출을 취소하지 않아 서버가 지정한 `customName`이 표시되게 한다.
- 명령어 자동완성은 빈 입력에서 전체 후보를 표시하고, prefix/contains/한글 초성 매칭을 지원한다.
- 닉네임/탭리스트 자동완성 후보는 raw가 아니라 표시용 문자열이다. legacy 색상 코드, HEX 색상 코드, `§` 서식 코드, `\n` escape는 후보에서 제거하거나 공백으로 치환한다.
- 변경 성공 메시지는 실제 작업 대상과 변경 내용을 표시한다. 본인 작업은 `닉네임을 {value}로 변경했습니다.`, 타인 작업은 `{player}님의 닉네임을 {value}로 변경했습니다.` 형식을 사용한다.
- 칭호, 상태 문구, 정적/그라데이션 색상, 색상 초기화, 닉네임/칭호 표시 모드도 같은 규칙을 사용한다. 색상 메시지는 적용 영역과 색상값을, 표시 모드 메시지는 적용 영역, 모드, 선택 라인을 포함한다.
- 기존 외부 `messages.yml`의 구형 성공 문구에 필수 placeholder가 없으면 상세 정보가 누락되지 않도록 새 기본 템플릿을 사용한다.
- 콘솔에서는 대상이 명시된 직접 대상 명령 구조, 대상 지정 리셋, 닉네임 조회, NPC 제거, `reload/리로드`를 지원한다. 본인 대상 명령과 실행 위치가 필요한 NPC 소환만 플레이어 전용이다.
- `/nick reload`와 `/닉 리로드`는 `bbnicknames.reload` 권한을 사용하며 플레이어와 콘솔 모두 실행할 수 있다.
- reload는 `config.yml`, `messages.yml`, `players.yml`을 다시 읽는다. 새 설정을 profile parser, chat/tab, mod handshake, NPC, API 변경 검증, 외부 source 정리 서비스에 전달하고, 디스크의 player profile을 메모리에 다시 구성한다. 리스너나 scheduler를 재등록하지 않는다.
- reload 성공 시 온라인 플레이어의 chat/tab 표시를 다시 계산하고 mod-capable 플레이어에게 `SYNC_FULL`을 전송한다. `npc.display-name`은 저장된 NPC 위치 주변의 marker NPC에만 갱신한다.
- 리로드로 chat/tab 표시를 끄면 BBNickNames가 변경하기 전의 표시 이름을 복원한다. 적용 이후 다른 플러그인이 이름을 바꿨다면 그 이름을 유지한다.

NPC 입력 금지:

- legacy 색상 코드
- HEX 색상 코드
- `§` 색상/서식 코드
- `\n` 줄바꿈 escape
- 실제 줄바꿈

## 15. 외부 API

확정:

- Paper 플러그인은 Bukkit `ServicesManager`로 API를 등록한다.
- Fabric 서버는 별도 플랫폼 어댑터를 사용한다. Bukkit 서비스 등록과 권한 연동은 Paper에 속한다.
- 외부 API는 조회와 prefix/status 제한 쓰기만 제공한다.
- raw nickname 직접 변경 API는 제공하지 않는다.
- public API entrypoint는 `kr.meeor.nickname.api.BBNickNamesApi`이다.
- API 구현체는 `server.api.BBNickNamesApiImpl`에 두고, 외부 플러그인은 구현체를 직접 참조하지 않는다.
- API 결과는 전부 immutable record로 복사해 반환한다.
- 내부 mutable `NicknameProfile`과 source slot map은 노출하지 않는다.
- 제한 쓰기는 caller가 arbitrary source string을 넘기지 않고 `Plugin sourcePlugin`을 넘긴다.
- prefix API는 단일 칭호 필드인 `prefixRaw`를 수정한다.
- status API는 `sourcePlugin.getName()`을 source key로 사용한다.
- prefix/status 제한 쓰기는 Phase 12의 common parser 검증, 저장, rollback, display refresh, `SYNC_PLAYER` 경로를 그대로 사용한다.
- null `Plugin` 또는 null `Player`는 실패 result로 반환한다.

조회 메서드:

```java
Optional<NicknamePlayerView> findByUuid(UUID ownerUuid);
Optional<String> getNickname(UUID ownerUuid);
Optional<String> getPrefix(UUID ownerUuid);
Optional<String> getEffectivePrefix(UUID ownerUuid);
BBNickNamesResolveResult resolvePlayer(String query);
List<BBNickNamesSearchResult> searchPlayers(String query, int limit);
List<String> completePlayerNames(String query, int limit);
List<String> completeTabListNames(String query, int limit);
```

제한 쓰기 메서드:

```java
ApiWriteResult setPrefix(Plugin sourcePlugin, Player player, String raw);
ApiWriteResult setPrefix(Plugin sourcePlugin, UUID ownerUuid, String raw);
ApiWriteResult clearPrefix(Plugin sourcePlugin, Player player);
ApiWriteResult clearPrefix(Plugin sourcePlugin, UUID ownerUuid);
ApiWriteResult setStatus(Plugin sourcePlugin, Player player, String raw);
ApiWriteResult setStatus(Plugin sourcePlugin, UUID ownerUuid, String raw);
ApiWriteResult clearStatus(Plugin sourcePlugin, Player player);
ApiWriteResult clearStatus(Plugin sourcePlugin, UUID ownerUuid);
```

금지:

- `setNicknameRaw`
- `resetNicknameRaw`
- mutable profile 반환
- source slot map 반환
- 외부 plugin이 임의 문자열 source로 status slot을 직접 삭제하는 API

오프라인 쓰기:

- `Player` 기반 prefix/status API는 온라인 플레이어 즉시 갱신용이다.
- `UUID` 기반 prefix/status API는 오프라인 플레이어도 저장 수정할 수 있다.
- UUID 대상이 온라인이면 저장 후 display refresh와 `SYNC_PLAYER`를 즉시 수행한다.
- UUID 대상이 오프라인이면 `players.yml`에 저장만 하고 다음 접속 때 적용한다.
- UUID 기반 prefix API도 단일 칭호 필드를 수정한다.
- UUID 기반 status API는 `Plugin sourcePlugin` 이름을 source key로 사용하며, 다른 플러그인의 status slot을 수정하지 않는다.

## 15.1. 중복 검사와 검색

확정:

- duplicate key는 저장하지 않고 raw 값에서 매번 재계산한다.
- nickname raw만 중복 검사 대상이다.
- prefix/status는 중복 검사에서 제외한다.
- 신규 nickname 설정은 저장된 nickname raw, 저장된 lastKnownMinecraftName, 온라인 플레이어 실제 이름과 충돌하면 거부한다.
- 자기 자신의 실제 Minecraft 이름과 같은 nickname은 허용한다.
- 기존 저장 데이터가 이미 중복이면 자동 삭제하거나 수정하지 않는다.
- resolve 결과는 `FOUND`, `NOT_FOUND`, `AMBIGUOUS`를 명확히 구분한다.
- search 결과는 UUID, 실제 이름, nickname raw만 노출하고 내부 mutable profile은 노출하지 않는다.

duplicate key 정규화:

- legacy `&` 색상/장식 제거
- `§` formatting 제거
- HEX 색상 제거
- `\n` escape 제거
- 실제 newline/carriage return 제거
- 모든 공백 제거
- 제어 문자 제거
- Unicode `NFKC` 정규화
- 영문 대소문자 무시

## 16. 구현자가 임의로 바꾸면 안 되는 것

- `bbnicknames:main` channel
- protocol version `7`
- 기본 vertical offset `0.0`
- 기본 닉네임 색상 흰색
- 줄바꿈 escape `\n`
- `/n` 미지원
- 실제 Minecraft 이름/UUID 유지
- 서버 최종 검증 원칙
- 클라이언트 렌더링 원칙
- `common`의 platform API 금지
- `1.21.11` 우선 구현
- `1.16.x`부터 최신까지 장기 지원 목표
- Java 21과 Mojang mappings 우선
- 모드 미설치/불일치 접속은 최대 30초 반복 검증 후 킥
- 정상 handshake 응답 후 반복 검증 즉시 중지
- `mod-check.enabled: false`로 검증 비활성화 가능

## 17. 나중에 결정해도 되는 것

- GUI 이미지 실제 디자인
- 거리별 scale/opacity 세부 수치
- 애니메이션 색상 preset 목록
- 하위 버전별 정확한 Fabric Loom/source set 구성
- Paper 외 서버 플랫폼의 세부 API
- 외부 scoreboard plugin 충돌 호환 모드
- 저장소를 YAML에서 DB로 바꾸는 문제
