# BBNickNames

마인크래프트에서 닉네임, 칭호, 상태를 이름표·탭·채팅에 표시한다. Paper 서버 플러그인, Fabric 전용 서버 모드, Fabric 클라이언트 모드를 제공한다.

## 빌드

Python 3과 Gradle 9.6 이상, Java 17·21·25 도구 체인이 필요하다. 저장소 루트에서 실행한다.

```powershell
python new/package-minecraft.py
```

빌드하면 플랫폼별 멀티버전 통합 JAR 3개가 `dist/`에 생성된다. 저장소에는 빌드에 필요한 소스와 설정을 올린다.

## 문서

- [설치 파일과 버전 지원 범위](new/COMPATIBILITY.md)
- [현재 구현 기준](new/IMPLEMENTATION_DECISIONS.md)
- [Paper 외부 연동 API](new/API_USAGE.md)
- [런타임 검증 체크리스트](new/RUNTIME_TEST_CHECKLIST.md)

## 사용 안내

이 프로젝트의 소스는 자유롭게 가져가 사용하거나 수정해도 됩니다. 사용과 수정에 따른 결과는 사용자 본인의 책임이며, 제작자는 그로 인해 발생한 문제나 손해에 책임을 지지 않습니다.
