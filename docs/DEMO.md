> For Fabric and recipient approval, use the [Stage 2 guide](STAGE2.md). The notes below describe the original local mode.

# AgriChain practical demonstration

## A five-minute walkthrough

**Start the application.** On Windows, extract the ZIP to a writable folder, install Java 17 and open **Start-AgriChain.cmd**. The browser opens at [localhost](http://localhost:8080). If you changed the port, use the new address. Keep the command window open.

| Time | Demonstration | What the examiner should see |
| --- | --- | --- |
| 0–1 min | Enter `AC-1001` on the home page. Open the first two hash sections. | The original batch hash equals the first event’s previous hash. There are four events and a green verification result. |
| 1–2 min | Use **Create account** to make the three fictional accounts below. Register the farmer last and sign in. | Distinct role dashboards. The farmer can register a batch. |
| 2–3 min | Register sugarcane, 1750.50 kg, today’s harvest date and Baramati, Maharashtra. Save the ID and download its QR. | A unique batch ID, original record and label. No later events exist yet. |
| 3–4 min | As the farmer, use **Add event → Handoff**, enter the distributor email and the pickup location. Sign out. As distributor add a transport update at Hadapsar and hand off to the retailer. | The former holder loses write access. The distributor’s history persists and each event links to the preceding hash. |
| 4–5 min | As retailer select **Delivered to store** and enter Kothrud, Pune. Sign out. Choose **Scan QR code**, select the saved PNG and press **Read QR code**. | The original QR still opens the updated journey. Guests see the history and verification result. The batch is closed for further updates. |

Use unique passwords of at least ten characters with uppercase, lowercase and numeric characters. The fictional accounts below are suggestions for manual registration, not existing credentials.

| Display name | Role | Example sign-in email |
| --- | --- | --- |
| Pune Produce | Distributor | carrier@example.test |
| Kothrud Market | Retailer | shop@example.test |
| Baramati Farm | Farmer | farm@example.test |

If those emails already exist, sign in with the previously chosen passwords or use different addresses. A guest can trace any batch using the ID. For a phone-camera demo, configure the base URL as described in the README before generating a label.

## मराठीत प्रात्यक्षिक

1. ZIP फाइल पूर्णपणे Extract करा. संगणकावर Java 17 असणे गरजेचे आहे. **Start-AgriChain.cmd** उघडा. सुरू झालेली काळी विंडो चालू ठेवा.
2. **AC-1001** हा नमुना क्रमांक टाका. टोमॅटो कुठे पिकवले, त्यांची वाहतूक कोणी केली आणि ते दुकानात कधी पोहोचले हे दाखवा.
3. **Farmer**, **Distributor** आणि **Retailer** या तीन भूमिकांसाठी वेगवेगळे ईमेल वापरून खाती तयार करा. नमुन्यातील बॅच फक्त पाहता येतात.
4. शेतकऱ्याच्या खात्यातून **Register batch** निवडा. पीक, वजन, कापणीची तारीख आणि गाव यांची माहिती भरा. बॅचचा क्रमांक लिहून ठेवा आणि QR डाउनलोड करा.
5. **Handoff** करताना वितरकाच्या नोंदणीकृत खात्याचा ईमेल भरा. यानंतर त्या बॅचची पुढची नोंद वितरक करेल. वितरकाच्या खात्यातून वाहतुकीचे ठिकाण नोंदवा आणि बॅच दुकानदाराकडे सोपवा.
6. दुकानदाराच्या खात्यातून **Delivered to store** निवडा. आता साइन आउट करा. आधी जतन केलेला QR फोटो अपलोड करून बॅचचा संपूर्ण प्रवास दाखवा.

## Viva questions

**What is the problem?** Produce changes hands several times. A single batch ID connects origin, custody and delivery records for review by a customer.

**Why is the project called blockchain-based?** It uses a blockchain concept. Each event contains the preceding record’s SHA-256 hash. The prototype uses one H2 database. There are no independent validators, distributed consensus or smart contracts.

**What does a QR code contain?** It encodes the public trace URL. The URL stays the same when new events are added. The server fetches current records and verifies them on each visit.

**Can you demonstrate a mismatch?** Run the test below in PowerShell. It changes one stored event in an isolated test database and asserts both a failed verification result and a visible warning on the consumer page. The live demo database stays unchanged.

```powershell
.\mvnw.cmd "-Dtest=AgriChainTests#detectsAlteredEventAndWarnsConsumer" test
```

**Why O(n)?** The verifier reads the original batch and checks each of n events once. With bounded field lengths, this takes linear time. This implementation also holds the n records in memory for display.

**बदल कसा ओळखता येतो?** प्रत्येक नोंदीचा हॅश काढताना मागच्या नोंदीचा हॅश वापरला जातो. तपासणी करताना पुन्हा हॅश काढून साठवलेल्या हॅशशी तुलना केली जाते. फरक आढळल्यास इशारा दिसतो आणि पुढील नोंदी थांबतात. मूळ माहिती खरी आहे का हे या तपासणीवरून ठरवता येत नाही.
