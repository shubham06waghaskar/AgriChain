# AgriChain · Stage 2 lab

**BE Computer Engineering · Group 17 · JSPM Narhe Technical Campus**

Use this branch for the two-step handoff and Fabric demonstration. The original public site and the sample IDs are separate. A new batch on this lab will only resolve on this lab.

## Which version should I open?

| Goal | How to start | What the trace proves |
| --- | --- | --- |
| Real Fabric, no Docker Desktop | GitHub Codespaces, WSL2 Ubuntu or Linux. Run `bash fabric/start.sh` | Local hashes, transaction history and current holder compared with the Fabric network |
| Practise on Windows with Java 17 | Double-click `Start-Stage2-Windows.cmd` | Local H2 history with Accept / Reject. No blockchain receipts |
| Original one-step demo | `Start-AgriChain.cmd` or `bash scripts/start.sh` | Local hash chain, immediate transfer |

**मराठी** · पूर्ण Fabric demo साठी खालील Linux पद्धत वापरा. Docker Desktop आवश्यक नाही. फक्त Windows वर सराव करायचा असल्यास ZIP पूर्ण काढून `Start-Stage2-Windows.cmd` उघडा. स्थानिक पद्धतीत QR, Accept आणि Reject चालतात. त्यात Fabric transaction ID मिळणार नाही. नवीन बॅच तयार करा. AC-1001 हा फक्त पाहण्यासाठीचा नमुना आहे.

## Start a private Fabric lab

1. On GitHub, select **stage-2-fabric** before choosing **Code → Codespaces → Create codespace**. Check your Codespaces allowance before creating one. Stop the codespace after use. If using an existing codespace, check `git branch --show-current`. Linux or WSL2 users can clone directly with the commands below. Keep the project inside the Linux home directory on WSL.
2. Use a Java 17 JDK, Python 3.10+, Bash, curl, tar, sha256sum, an internet connection and a writable folder. GitHub Codespaces uses the included Java dev container. Allow several minutes for initial downloads and builds. Use a regular user account. No Docker daemon, database server or API key is needed.
3. From the repository root run `bash fabric/start.sh`. Wait for **Three peers ready** and **Open http://localhost:8080**. In Codespaces open forwarded port **8080** in the Ports tab. Keep it private. On the same machine visit [localhost](http://localhost:8080). Do not expose peer, orderer, admin or chaincode ports.
4. Stop using Ctrl+C. Run the same command to reopen this lab. Keep the workspace for a later viva. The first fetch checks the official Fabric 2.5.17 Linux package against its pinned SHA-256 digest.

~~~bash
git clone --branch stage-2-fabric https://github.com/shubham06waghaskar/AgriChain.git
cd AgriChain
bash fabric/start.sh
~~~

**मराठी** · GitHub वर branch चे नाव तपासा. Codespaces च्या Terminal मध्ये फक्त `bash fabric/start.sh` चालवा. **Ports → 8080 → Open in Browser** निवडा. सर्व सदस्यांची खाती एकाच सर्व्हरवर तयार करा. वेगळ्या Codespace मध्ये वेगळा डेटाबेस असतो. गरज नसताना Codespace बंद करा.

## Five-minute presentation

Prepare fictitious farmer, distributor and retailer accounts using separate emails. Do not use real personal data in the public notes. Sign out before switching roles, or use three browser profiles.

| Account | Action | What should happen |
| --- | --- | --- |
| Farmer | Register 1750.50 kg Sugarcane, Baramati, past harvest date. Save the QR PNG. | A new AC code appears. Wait for **Ledger · Confirmed**. |
| Farmer | Record a Handoff to the distributor's registered email. | The current holder stays the farmer and writes pause while the transfer is pending. |
| Distributor | Open the incoming request, enter a location and select Reject. | The farmer keeps custody. The rejected request remains in history. |
| Farmer → Distributor | Request again. The distributor selects Accept. | Custody passes to the distributor. Inspect both separate receipts. |
| Distributor | Add a Transport update. Then request a handoff to the retailer. | Transport does not change the holder. |
| Retailer | Accept, then mark Delivered to store. | The batch is closed. No further writes. |
| Guest | Upload the first PNG on the same server via Scan a QR code. | The timeline and nine transaction IDs match. |

After every change, allow time for the ledger. Use **Refresh proof** until confirmed. The dashboard compares the current head. A full trace additionally checks the entire receipt list. For a private Codespace, use the photo upload in the signed-in browser if the phone cannot open its URL.

**मराठी** · शेतकऱ्याकडून प्रथम माल सुपूर्द करण्याची विनंती पाठवा. वितरकाने नकार दिल्यास ताबा शेतकऱ्याकडेच राहतो. दुसऱ्यांदा विनंती स्वीकारल्यावरच वितरक पुढची नोंद करू शकतो. दुकानात माल पोहोचल्यावर दुकानदार स्वीकार व वितरण नोंदवतो. शेवटी लॉगआउट करून पहिला QR फोटो अपलोड करा. प्रत्येक घटनेनंतर Pending असल्यास Refresh proof करा. Confirmed आल्यावर पुढे जा.

## What actually runs

- One local Raft orderer on port 7050 and a channel named `supply`. Three peer organizations have separate MSPs, TLS certificates, ledger storage and Java chaincode services. FarmMSP uses port 7051, TransitMSP 8051 and RetailMSP 9051. Admin and member credentials are generated with cryptogen when creating a lab.
- The Java 17 contract in [Custody.java](../fabric/chaincode/src/main/java/in/agrichain/ledger/Custody.java) runs as an external service per peer. Each service binds to loopback on its peer port plus 10. The default channel endorsement policy requires a majority of the three organizations. Deployment approval and a human accepting a handoff are separate actions.
- [FabricClient](../src/main/java/in/agrichain/FabricClient.java) uses the Java Fabric Gateway with one client identity per organization. The application authenticates individual members. The contract checks the signer's MSP, the prior holder, expected recipient, step number, previous digest and state. A handoff can go to a different distributor or retailer.
- Transactions are RegisterBatch, RequestHandoff, AcceptHandoff, RejectHandoff, AddTransportEvent and MarkDelivered. Read-only proposals are VerifyBatch and GetBatchHistory. The on-chain records hold pseudonymous account references, operations, sequence, hashes, decisions and IDs. Account passwords, contact details and the full notes remain off chain. The web trace intentionally displays names and notes.
- H2 and Fabric are separate stores. An H2 transaction saves the event and a durable outbox entry. The publisher waits for a valid commit and stores the transaction ID from the ledger. Identical retries return the original receipt. A conflicting duplicate fails. Pending, Offline and Mismatch pause further writes. Pending records retry after errors. Persistent failures require inspection of the lab logs.
- Each new Fabric batch is bound to its own history. Preloaded samples and local practice records never acquire fabricated receipts. SHA-256 verification alone does not imply a Fabric commit. The network does not prove real-world crop quality or the truth of a submitted location.

## Test and inspect

~~~bash
bash mvnw -B -ntp clean verify
bash mvnw -B -ntp -f fabric/chaincode/pom.xml clean verify
AGRI_LAB="$PWD/.fabric/test-run" bash fabric/start.sh --test
~~~

Stop other lab processes first. The last command starts an isolated lab, submits actual HTTP forms with CSRF and role-specific sessions and uploads a QR PNG. It checks a wrong-recipient attempt, a refusal, two accepted handoffs, transport, final delivery, guest verification and agreement between the three peers. It prints the nine transaction IDs and elapsed polling times, then stops. It uses temporary-style test accounts with random names in the chosen lab. Keep this test directory separate from any demonstration you want to retain.

### Troubleshooting and limits

- All state, logs and MSP credentials default to the ignored `.fabric/` directory. Use `AGRI_LAB` to select a separate location. Never upload it. If changing the contract source or moving the working folder, start in a fresh lab directory and keep the old directory private.
- Check `web.log`, `orderer.log`, `peer-farm.log`, `cc-farm.log` and the corresponding transit and retail logs. Free the stated ports or stop another lab. A first build needs access to Maven Central and GitHub releases.
- This lab assumes a trusted single machine. Peer and orderer connections use TLS, while the external Java services use local loopback. The three organizations share a machine and the application manages service identities. Production would require separately operated infrastructure, protected per-user keys, verified roles, network hardening, monitoring and a resilient orderer cluster.
- The original Render web service, GitHub Pages and the Docker Compose definition do not host this network. Only run the lab locally or in a private development environment. The launcher has no cloud provisioning or paid deployment step.
- The official peer checks network interfaces during startup. Environments that forbid interface enumeration can stop it with a netlink error. Use a standard Linux development machine or Codespace. No modified Fabric binary is included here.

[Fabric project release](https://github.com/hyperledger/fabric/releases/tag/v2.5.17) · [External chaincode services](https://hyperledger-fabric.readthedocs.io/en/latest/cc_service.html) · [Java Gateway](https://hyperledger.github.io/fabric-gateway/main/api/java/)
