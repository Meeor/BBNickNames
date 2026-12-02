# BBNickNames API 사용 문서

다른 Paper 플러그인이 BBNickNames의 닉네임/칭호/상태를 조회하고, 자동완성 후보를 만들거나, 칭호와 상태를 제한적으로 변경할 때 사용하는 API이다.

공개 진입점은 `kr.meeor.nickname.api.BBNickNamesApi`이며 Bukkit `ServicesManager`에 등록된다. 외부 플러그인은 `BBNickNamesApiImpl` 또는 내부 profile 클래스를 직접 참조하지 않는다.

## 의존성과 조회

소비 플러그인의 `plugin.yml`:

```yaml
softdepend:
  - BBNickNames
```

Gradle에서는 서버 플러그인 JAR를 런타임에 포함하지 않고 `compileOnly`로 참조한다.

```kotlin
dependencies {
    compileOnly(files("libs/BBNick-server-plugin-1.0.0.jar"))
}
```

API 조회:

```java
RegisteredServiceProvider<BBNickNamesApi> registration =
        Bukkit.getServicesManager().getRegistration(BBNickNamesApi.class);

if (registration == null) {
    return;
}

BBNickNamesApi api = registration.getProvider();
```

BBNickNames가 disable되면 서비스 등록도 해제된다. 장기간 구현체를 캐시하는 플러그인은 BBNickNames의 disable/reload 이후 기존 참조를 사용하지 않아야 한다.

## 스레드 규칙

모든 `BBNickNamesApi` 메서드는 Bukkit 메인 스레드 전용이다. 비동기 이벤트나 별도 executor에서 호출하면 `IllegalStateException`이 발생한다. 비동기 작업 결과를 적용하려면 소비 플러그인의 scheduler로 메인 스레드에 넘긴다.

```java
Bukkit.getScheduler().runTask(this, () -> {
    ApiWriteResult result = api.setPrefix(this, ownerUuid, "&7[VIP]");
});
```

## 조회 값

```java
Optional<String> nickname = api.getNickname(ownerUuid);
Optional<String> prefix = api.getPrefix(ownerUuid);
Optional<NicknamePlayerView> view = api.findByUuid(ownerUuid);
```

- `getNickname`: 변경 닉네임 raw가 있을 때만 반환한다.
- `getPrefix`: 현재 단일 칭호 raw가 있을 때만 반환한다.
- `getEffectivePrefix`: 호환용 alias이며 현재는 `getPrefix`와 같다.
- `findByUuid`: 저장 profile 또는 온라인 플레이어가 있으면 immutable view를 반환한다.
- 설정되지 않은 nullable raw 필드는 `null`이며 단일 getter는 `Optional.empty()`이다.

`NicknamePlayerView`는 다음 값만 노출한다.

```java
UUID ownerUuid();
String minecraftName();
String nicknameRaw();
String prefixRaw();
String statusRaw();
String effectivePrefixRaw();
String effectiveStatusRaw();
```

`statusRaw`는 BBNickNames 본체가 직접 설정한 상태이고, `effectiveStatusRaw`는 직접 상태가 있으면 그 값을, 없으면 외부 플러그인 source slot 값을 공백으로 결합한 실제 표시 값을 반환한다. slot 결합 순서는 공개 API 계약이 아니므로 소비 플러그인이 순서에 의존하면 안 된다. 내부 mutable profile, source slot map, 색상 모드, 애니메이션 모드, 줄 선택 상태는 API로 노출하지 않는다.

외부 UI에서 필요한 부분만 선택해 조합할 수 있다.

```java
String minecraftName = player.getName();
String nickname = api.getNickname(ownerUuid).orElse(minecraftName);
String prefix = api.getPrefix(ownerUuid).orElse("");
String display = prefix.isBlank() ? nickname : prefix + " " + nickname;
```

클라이언트 머리 위 렌더러는 `viewer != owner` 정책으로 본인 이름표를 표시하지 않지만, API 소비 플러그인의 GUI/보스바/로그에는 이 제한이 강제되지 않는다.

## 플레이어 확인과 검색

`resolvePlayer`는 변경 닉네임과 실제 Minecraft 이름을 정규화한 뒤 정확히 일치하는 대상을 찾는다.

```java
BBNickNamesResolveResult result = api.resolvePlayer(input);

switch (result.status()) {
    case FOUND -> {
        NicknamePlayerView match = result.matches().getFirst();
    }
    case NOT_FOUND -> {
    }
    case AMBIGUOUS -> {
        // 저장 데이터에 중복이 있으면 matches에 후보가 모두 들어 있다.
    }
}
```

부분 검색과 자동완성:

```java
List<BBNickNamesSearchResult> matches = api.searchPlayers(input, 20);
List<String> names = api.completePlayerNames(input, 20);
List<String> tabNames = api.completeTabListNames(input, 20);
List<String> nicknameKeys = api.getNicknameSuggestions();
List<String> nicknameDisplays = api.getNicknameDisplaySuggestions();
```

- 빈 검색어도 허용하며 `limit` 범위에서 후보를 반환한다.
- `limit <= 0`이면 빈 목록을 반환한다.
- `completePlayerNames`/`completeTabListNames`는 기존 호환용 검색 결과이며 변경 닉네임 우선, 없으면 실제 이름이다. 닉네임 값은 공백이 제거된 단일 argument용 key로 반환한다.
- 자동완성 문자열에서는 색상/장식 코드가 제거되고 `\n`은 공백으로 정리된다.
- UUID, 실제 이름, raw 닉네임이 모두 필요하면 `searchPlayers`를 사용한다.

### 표시 닉네임과 외부 자동완성 key

저장된 display nickname은 공백을 그대로 유지한다. BBNickNames 내부 `/nick` 자동완성은 공백이 있는 닉네임을 `"미오르 공주"`처럼 quote를 포함해 제안하지만, 외부 API의 기본 닉네임 suggestion은 별도 quote parser 없이 한 argument로 사용할 수 있도록 `미오르공주`처럼 공백 없는 lookup key를 반환한다.

- `getNicknameSuggestions()`: 현재 온라인 플레이어의 공백 없는 normalized nickname만 반환한다.
- `getNicknameDisplaySuggestions()`: 현재 온라인 플레이어의 사람이 읽는 display nickname을 반환한다.
- 두 메서드는 오프라인 저장 profile을 자동완성 후보에 노출하지 않는다.
- suggestion 생성은 저장된 nickname을 변경하지 않는다.

외부 역조회에는 원본 display 값과 normalized key를 모두 사용할 수 있다.

```java
BBNickNamesResolveResult displayMatch = api.resolveByNickname("미오르 공주");
BBNickNamesResolveResult keyMatch = api.resolveByNickname("미오르공주");
```

정확한 Minecraft username, 정확한 display nickname, normalized nickname 순으로 해석한다. normalized 결과가 여러 UUID와 충돌하면 첫 대상을 임의로 반환하지 않고 `AMBIGUOUS`를 반환한다. 오프라인 profile은 suggestion에는 나오지 않지만 `resolveByNickname` 직접 조회 범위에는 기존대로 포함된다.

## Raw 문자열 규칙

API는 문자열을 명령어 입력과 같은 raw 규칙으로 검증한다.

- 줄바꿈은 역슬래시와 `n` 두 글자인 `\n`만 지원한다.
- Java 소스에서는 `"첫째\\n둘째"`라고 작성해야 런타임 문자열에 `\n`이 들어간다.
- Java의 실제 개행인 `"첫째\n둘째"`는 거부된다.
- `/n`은 줄바꿈이 아니라 일반 문자이다.
- legacy 색상/장식은 `&a`, `&l`, `&r` 형식이다.
- HEX는 `#12ABCD` 또는 `&#12ABCD` 형식이다.
- `§` 문자는 기본 config에서 거부된다.
- 실제 PUA 문자(U+E001 등)는 그대로 보존한다.
- 역슬래시, `u`, HEX 4자리로 구성된 `\uXXXX` 6글자 패턴도 검증 전에 실제 Unicode 문자로 변환한다. 대문자 `\UXXXX`도 허용한다.
- surrogate pair 두 개(예: `\uD83D\uDE00`)도 순서대로 변환된다.
- HEX 4자리가 아닌 잘못된 패턴은 변환하지 않고 일반 문자열로 취급한다.

예시:

```java
String unicodeEscape = "\\" + "uE001";
String prefix = "&5[훈련병]\\n" + unicodeEscape;
ApiWriteResult result = api.setPrefix(this, ownerUuid, prefix);
```

위 값은 저장소와 API 조회 결과에서 `\uE001` 6글자가 아니라 실제 U+E001 문자 하나로 반환된다. 명령어에서도 `/nick set \uE001`처럼 입력하면 같은 변환 경로를 사용한다. 기존 `players.yml`에 저장된 유효한 `\uXXXX` 패턴도 로드 시 변환하고 다시 저장한다.

기본 제한은 nickname 3줄, prefix 2줄, status 2줄, 전체 visible length 1~32자이다. 실제 값은 서버 config에 따라 달라질 수 있으므로 실패 결과를 항상 처리한다.

### 색상 우선순위

API에는 색상 모드, 애니메이션 모드, 팔레트 또는 줄 선택을 변경하는 메서드가 없다. 색상이 필요하면 허용된 raw 쓰기 값에 `&` 또는 HEX 코드를 직접 포함한다.

닉네임/칭호 raw의 직접 색상은 해당 영역의 서버 설정 모드가 `none`일 때 표시된다. 관리자가 `static`, `gradient`, `rainbow`, `animated_gradient` 같은 override 모드를 적용한 상태라면 그 모드가 raw 색상보다 우선한다. API 쓰기는 기존 모드와 줄별 설정을 임의로 초기화하지 않는다. 상태(status)는 별도 모드 대상이 아니므로 raw 색상이 그대로 적용된다.

## 칭호 쓰기

칭호는 수동 명령어와 API가 같은 단일 `prefixRaw` 값을 사용한다. `setPrefix`는 전체 값을 교체하고 `clearPrefix`는 전체 값을 제거한다.

```java
ApiWriteResult result = api.setPrefix(this, player, "&7[VIP]");
ApiWriteResult offlineResult = api.setPrefix(this, ownerUuid, "&#12ABCD[VIP]");
ApiWriteResult clearResult = api.clearPrefix(this, ownerUuid);
```

기존 칭호에 덧붙이려면 반드시 먼저 읽고, 소비 플러그인에서 새 전체 문자열을 만든 뒤 저장한다.

```java
String current = api.getPrefix(ownerUuid).orElse("");
String next = current.isBlank() ? "&7[VIP]" : current + " &7[VIP]";
ApiWriteResult result = api.setPrefix(this, ownerUuid, next);
```

`setPrefix`는 기존 칭호를 덮어쓰므로 읽지 않고 호출하면 기존 칭호가 사라진다. 여러 플러그인이 같은 칭호를 수정하면 마지막 성공 저장이 이긴다. prefix는 플러그인별 source slot으로 분리되지 않는다.

## 상태 쓰기

상태는 소비 플러그인별 source slot을 사용한다. source key는 구현체가 `sourcePlugin.getName()`으로 결정하므로 임의 source 문자열이나 다른 플러그인의 slot을 지정할 수 없다.

```java
ApiWriteResult set = api.setStatus(this, player, "&aLIVE");
ApiWriteResult offlineSet = api.setStatus(this, ownerUuid, "&aLIVE");
ApiWriteResult clear = api.clearStatus(this, ownerUuid);
```

직접 설정된 `statusRaw`가 존재하면 외부 source slot보다 우선한다. 이 경우 `setStatus`가 성공해 저장돼도 화면에서는 직접 상태가 보일 수 있으므로 `effectiveStatusRaw`로 실제 표시 값을 확인한다.

`external-sources.remove-on-plugin-disable: true`이면 소비 플러그인이 disable될 때 그 플러그인 이름의 status slot이 모든 profile에서 제거된다. 이 옵션은 단일 값인 칭호에는 적용되지 않는다.

## 온라인과 오프라인 대상

- `Player` overload는 온라인 대상용이며 저장 후 display/tab/chat과 클라이언트 sync를 즉시 갱신한다.
- `UUID` overload는 오프라인 대상도 수정한다.
- UUID 대상이 온라인이면 저장 후 즉시 갱신한다.
- UUID 대상이 오프라인이면 `players.yml`에 저장하고 다음 접속 때 적용한다.
- 존재 여부를 확인할 수 없는 임의 UUID도 새 profile로 저장될 수 있으므로 호출자가 대상 UUID를 검증해야 한다.

## 변경 결과

모든 쓰기 메서드는 `ApiWriteResult(boolean success, String errorKey)`를 반환한다.

```java
ApiWriteResult result = api.setPrefix(this, ownerUuid, "&7[VIP]");
if (!result.success()) {
    getLogger().warning("칭호 변경 실패: " + result.errorKey());
}
```

성공하면 `success()`는 `true`, `errorKey()`는 빈 문자열이다. 실패하면 변경과 저장/동기화를 성공으로 처리하지 않는다.

대표 실패 key:

```text
nickname.invalid_source
nickname.empty
nickname.too_short
nickname.too_long
nickname.too_many_lines
nickname.invalid_hex
nickname.section_sign_disallowed
nickname.physical_newline_disallowed
nickname.save_failed
nickname.unknown_error
```

## 제공하지 않는 API

- 닉네임 raw 직접 set/reset
- 색상/애니메이션/줄 선택 모드 변경
- mutable profile 반환
- prefix/status source slot map 직접 반환
- 임의 source 문자열로 다른 플러그인의 status slot 변경 또는 삭제

닉네임 변경은 플레이어 명령어, 관리자 타인 명령어 또는 NPC GUI submit처럼 BBNickNames 본체의 중복 검사와 권한/횟수 정책을 통과해야 한다.

## 런타임 확인 항목

컴파일 성공만으로 외부 플러그인 연동 완료로 판단하지 않는다. 실제 보조 플러그인에서 다음을 확인한다.

- `ServicesManager` lookup 성공과 BBNickNames disable 후 서비스 해제
- 빈 입력 자동완성과 exact resolve의 `FOUND/NOT_FOUND/AMBIGUOUS`
- 온라인 `Player` 쓰기 직후 화면/탭/채팅/client sync
- 오프라인 UUID 쓰기 후 재접속 반영
- prefix 전체 덮어쓰기와 status source slot 분리
- raw `\n`, legacy/HEX, 실제 PUA 문자와 `\uXXXX` 변환, 물리 개행 거부
- 실패 `errorKey` 처리와 저장 실패 rollback
- 비동기 호출 시 `IllegalStateException`
