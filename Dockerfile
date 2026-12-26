FROM maven:3.9.11-eclipse-temurin-17 AS build
WORKDIR /build
COPY fabric/install.sh fabric/install.sh
RUN AGRI_LAB=/tmp/install FABRIC_DIST=/opt/fabric bash fabric/install.sh \
    && rm -f /opt/fabric/bin/configtxlator /opt/fabric/bin/discover /opt/fabric/bin/ledgerutil
COPY fabric/chaincode/pom.xml fabric/chaincode/pom.xml
COPY fabric/chaincode/src fabric/chaincode/src
RUN mvn -B -ntp -f fabric/chaincode/pom.xml clean verify
COPY pom.xml .
COPY src ./src
RUN mvn -B -ntp clean verify

FROM eclipse-temurin:17-jre
WORKDIR /app
RUN apt-get update && apt-get install -y --no-install-recommends python3 \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --gid 10001 agri && useradd --uid 10001 --gid agri --no-create-home agri \
    && mkdir -p /app/data && chown agri:agri /app/data
COPY --from=build /opt/fabric /opt/fabric
COPY --from=build /build/fabric/chaincode/target/classes fabric/chaincode/target/classes
COPY --from=build /build/fabric/chaincode/target/dependency fabric/chaincode/target/dependency
COPY --from=build /build/target/AgriChain.jar target/AgriChain.jar
COPY fabric/chaincode/src/main/java/in/agrichain/ledger/Custody.java fabric/chaincode/src/main/java/in/agrichain/ledger/Custody.java
COPY fabric/network.py fabric/container.sh fabric/
USER agri
EXPOSE 8080
ENTRYPOINT ["bash", "fabric/container.sh"]
