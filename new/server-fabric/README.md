# BBNickNames Fabric 서버 모드

Minecraft Java의 전용 Fabric 서버에서 닉네임, 칭호, 상태, 머리 위 이름표, 탭·채팅 표시, 닉네임 변경 NPC를 제공한다. 컴파일 확인 버전, Java 요구사항, 각 버전의 JAR 경로는 [Minecraft 버전별 빌드](../COMPATIBILITY.md)에 정리한다.

## 설치

1. 서버에 해당 Minecraft 버전의 Java, Fabric Loader, Fabric API를 준비한다.
2. 서버의 `mods/`에 통합본 `BBNick-fabric-server-1.0.0.jar`를 넣는다.
3. 플레이어의 Fabric 환경에는 통합본 `BBNick-fabric-client-1.0.0.jar`를 넣는다.

두 통합 JAR은 프로젝트 루트의 `dist/`에 생성된다. 빌드 명령은 [멀티버전 배포 안내](../COMPATIBILITY.md)에 정리한다.

## 관리

- 서버 콘솔 또는 바닐라 관리자(OP 레벨 2 이상)에서 `/nick` 또는 `/닉`으로 도움말을 연다.
- `/nick set [player] <nickname>`, `/nick reset [player]`, `/nick prefix`, `/nick status`, `/nick visible`, `/nick title-visible`, `/nick color`, `/nick nickmode`, `/nick prefixmode`, `/nick lookup`을 지원한다. 공백이 들어간 자기 닉네임이나 대상은 큰따옴표로 감싼다.
- 인게임 관리자는 `/nick npc spawn`으로 주민을 놓을 수 있다. Minecraft 1.21.9 이상에서는 `/nick npc spawn <Minecraft 이름>`으로 마네킹을 놓는다. `/nick npc remove`로 제거한다. 기본 설정에서 일반 플레이어는 NPC GUI로 닉네임을 한 번 바꿀 수 있다.
- `config/bbnicknames/config.json`은 첫 시작 시 생성된다. `requireClientMod` 기본값은 `true`다. 이름표·탭·채팅 표시, 글자/줄 제한, NPC 표시 이름과 변경 횟수를 설정할 수 있다. 적용 명령은 `/nick reload`다.
- 프로필은 `config/bbnicknames/players.yml`에, NPC 위치와 종류는 `config/bbnicknames/npc.json`에 저장한다. 잘못된 프로필 파일을 리로드하면 기존 메모리 데이터를 사용하고, 정상 파일을 다시 읽을 때까지 쓰기를 막는다.

## Paper에서 이전

Fabric 서버를 정지한 상태에서 Paper의 `plugins/BBNickNames/players.yml`을 `config/bbnicknames/players.yml`로 복사한다. 프로필 키는 Minecraft UUID이므로 계정의 UUID가 양쪽 서버에서 같아야 기존 데이터가 연결된다.

Fabric 설정은 `config.json`을 사용한다. Paper의 NPC는 Fabric에서 다시 소환한다. Bukkit 권한 노드, `ServicesManager` 기반 BBNickNames API, Paper의 `messages.yml`은 Paper 전용이다.
