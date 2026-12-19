# LegendAxe (Paper 1.21.4)
1. 플러그인 빌드:  mvn clean package  → target/LegendAxe.jar 를 서버 plugins/ 에 넣기 (Java 21)
2. 리소스팩: LegendAxe-ResourcePack.zip 을 웹에 올리고, server.properties 의
   resource-pack=<URL>, resource-pack-sha1=<SHA1>, require-resource-pack=true 설정
   (또는 config.yml 의 settings.resource-pack 에 url/sha1 입력)
3. 게임 내: /laxe give <닉네임> inferno_axe
4. 밸런스: /laxe set axes.inferno_axe.attack-damage 11   |   /laxe set settings.global-damage-multiplier 0.9
5. 새 도끼: tools/generate_pack.py 의 AXES 에 팔레트 추가 → 실행 → config.yml axes 에 같은 이름으로 추가
