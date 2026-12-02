# BBNickNames 멀티버전 배포

## 설치 파일

`dist/`에 플랫폼별 통합 JAR을 하나씩 생성한다.

| 설치 대상 | 사용할 파일 |
| --- | --- |
| Paper 서버 `plugins/` | `BBNick-paper-1.0.0.jar` |
| Fabric 전용 서버 `mods/` | `BBNick-fabric-server-1.0.0.jar` |
| Fabric 클라이언트 `mods/` | `BBNick-fabric-client-1.0.0.jar` |

교체할 때 설치 폴더에 있던 이전 BBNickNames JAR을 빼고 해당 통합 JAR을 넣는다. Paper는 서버의 정확한 Minecraft 버전으로 구현을 선택하고, Fabric Loader는 Minecraft·Java·Loader·Fabric API 조건을 맞춘 중첩 구현을 선택한다. 서버 종류에 해당하는 파일 하나와 플레이어 쪽 Fabric 클라이언트 파일을 사용한다.

## 지원 범위

| 플랫폼 | 1.20.1~26.3 정식 릴리스 조립 결과 |
| --- | --- |
| Paper 서버 | 공개 API가 있는 21개 버전 |
| Fabric 서버 | 23개 버전 전체 |
| Fabric 클라이언트 | 23개 버전 전체 |

버전별 JAR은 각 통합본을 만드는 입력이다. 전체 대상은 [고정 버전 목록](gradle/minecraft-fabric-api.properties)에서 확인할 수 있다.

## 빌드 방법

저장소 루트에서 `python new/package-minecraft.py`를 실행하면 전체 대상을 조립하고 `dist/`에 배포용 JAR 3개를 만든다. Gradle이 PATH에 없거나 9.6 미만이면 `--gradle`에 Gradle 9.6 이상 실행 파일 경로를 지정한다. `--offline`은 캐시된 의존성을 사용한다. 이전 빌드의 입력 JAR이 있을 때 `--reuse-fabric`과 `--reuse-paper`를 사용하면 해당 파일을 검증한 뒤 재사용한다.

개별 구현을 빌드할 때 `target_minecraft`를 생략하면 1.21.11을 사용한다. PowerShell에서는 `-P` 인수 전체를 따옴표로 감싼다.

```powershell
gradle -p new :server-plugin:assemble '-Ptarget_minecraft=1.20.1' '-Ptarget_platform=paper'
gradle -p new :server-fabric:assemble '-Ptarget_minecraft=1.20.1' '-Ptarget_platform=fabric-server'
gradle -p new :client-fabric:assemble '-Ptarget_minecraft=1.20.1' '-Ptarget_platform=fabric-client'
```

| Minecraft 대상 | 플랫폼 소스의 Java 도구 체인 |
| --- | --- |
| 1.20.1~1.20.4 | 17 |
| 1.20.5~1.21.11 | 21 |
| 26.1~26.3 | 25 |

공통 모듈은 Java 21 도구 체인으로 컴파일해 Java 17 바이트코드를 생성한다. 26.3 Fabric 개발에는 Gradle 9.6 이상을 사용한다. 1.21.11 Fabric의 Loader는 0.19.4 버전을 유지하고, 그 밖의 Fabric 대상에는 Loader 0.20.1을 사용한다. Fabric API 기본 의존성은 [버전별 고정 목록](gradle/minecraft-fabric-api.properties)에서 관리한다. [Fabric 26.3 개발 안내](https://fabricmc.net/2026/09/15/263.html)

Paper API가 없는 1.21.2와 26.1에서는 `'-Ptarget_platform=fabric-server'` 또는 `'-Ptarget_platform=fabric-client'`로 Fabric 모듈을 각각 선택한다.

## 버전별 입력 JAR 경로

| 플랫폼 | 버전별 JAR 위치 |
| --- | --- |
| Paper 서버 | `new/server-plugin/build/versions/<Minecraft 버전>/libs/` |
| Fabric 서버 | `new/server-fabric/build/targets/<Minecraft 버전>/libs/` |
| Fabric 클라이언트 | `new/client-fabric/build/targets/<Minecraft 버전>/libs/` |

기본 대상인 1.21.11은 각 모듈의 `build/libs/`에 기존 이름으로 생성한다.

## 동작 차이

- 플레이어 프로필 데이터와 이름표 통신 형식은 버전별 서버에서 같은 형식을 사용한다.
- 마네킹 엔티티는 Minecraft 1.21.9부터 제공된다. 그보다 이른 서버에서는 주민 NPC를 사용할 수 있다.
- 인게임 기동·접속·기능 확인은 보류한다.

## 통합 JAR 확인

- Paper 구현 21개를 다시 조립했다. 최종 통합 JAR에서 Java 17의 1.20.1 구현과 Java 25의 26.3 구현을 선택해 클래스와 YAML 리소스를 불러왔다. 미지원 버전과 Java가 부족한 조합도 확인했다.
- Fabric Loader 0.20.1에 Minecraft와 Fabric API의 버전 정보를 주어, Java 17·21·25에서 각각 유효한 중첩 구현만 선택되는지 확인했다. 0.19.4에서도 기존 1.21.11 구성을 확인했다.
- 로더 선택은 `new/scripts/VerifyFabricBundle.java`에서 재검사할 수 있다. Java 실행 클래스 경로에 확인할 Fabric Loader와 해당 ASM 라이브러리를 넣고, 인수로 Fabric 서버 JAR, 클라이언트 JAR, `gradle/minecraft-fabric-api.properties`를 순서대로 전달한다.

## Paper 공식 배포 예외

| Minecraft | Paper 서버 플러그인 빌드 및 공식 서버 배포 |
| --- | --- |
| 1.20.3 | 공개 API로 플러그인 JAR을 빌드했다. 공식 서버 빌드 목록에서는 확인되지 않는다. |
| 1.20.5, 26.1.1 | 플러그인 JAR을 빌드했다. 공식 Paper 서버는 알파 빌드만 공개됐다. |
| 1.21.2, 26.1 | 정확한 버전에 해당하는 공개 Paper API와 서버 빌드가 없어 Paper 대상에서 제외한다. |

[Paper 공식 버전 및 빌드 목록](https://fill.papermc.io/v3/projects/paper)
