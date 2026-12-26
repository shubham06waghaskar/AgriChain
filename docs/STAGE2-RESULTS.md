# Stage 2 · Test record

One Linux lab run followed 1,750.50 kg of sample sugarcane from Baramati through a distributor to a retailer. The original QR image for `AC-1F956758C8` still opened the completed trace after delivery. The three peers returned the same nine transaction IDs, in the same order, as the web trace.

**मराठी** · शेतकऱ्याने दिलेली पहिली विनंती वितरकाने नाकारली. मालाचा ताबा शेतकऱ्याकडेच राहिला. पुढची विनंती स्वीकारल्यावर ताबा बदलला. मूळ QR वापरून लॉगिन न करता पूर्ण प्रवास तपासला. तिन्ही संस्थांच्या नऊ नोंदी जुळल्या. स्वतः प्रयोग करताना नवीन बॅच व नवीन transaction IDs मिळतील.

## Checks performed

| Check | Observed result |
| --- | --- |
| Spring Boot application | 16 tests passed, zero failures, errors or skips |
| Java chaincode | 4 tests passed, zero failures, errors or skips |
| Wrong recipient | Retailer attempt to accept the distributor's request returned HTTP 403 |
| Guest trace | First PNG uploaded again, final status Delivered and ledger Confirmed |
| Peer queries | FarmMSP, TransitMSP and RetailMSP each matched all nine IDs |
| Local practice mode | Same decisions and QR scan succeeded on the Java app with an in-memory H2 database and no ledger receipts |

## Receipt sequence

| Step | Action | Status after action | Transaction ID prefix | Wait (s) |
| --- | --- | --- | --- | ---: |
| 0 | Farmer registers crop | Registered | `c55cd3dec509` | 3.31 |
| 1 | Farmer requests transfer | Awaiting acceptance | `a8df1d53ce40` | 1.13 |
| 2 | Distributor rejects | Handoff declined | `2cd7fc60a8e9` | 1.16 |
| 3 | Farmer requests again | Awaiting acceptance | `ec2b432b3439` | 2.20 |
| 4 | Distributor accepts | With distributor | `52c413662423` | 2.18 |
| 5 | Distributor logs transport | In transit | `79f0da65a1ae` | 1.14 |
| 6 | Distributor requests transfer | Awaiting acceptance | `556d6e6c7bd0` | 2.16 |
| 7 | Retailer accepts | At retailer | `69fdf71adffd` | 2.19 |
| 8 | Retailer confirms delivery | Delivered | `bee2170cbdf8` | 2.15 |

The wait begins after the HTTP form submission returns. It includes polling and page rendering. These timings describe one run and do not measure network throughput. The IDs refer to a disposable private lab and cannot be looked up on the separately hosted demo.

## Reproduce

Follow [the setup guide](STAGE2.md) and run the command below in the repository root with other labs stopped. Your batch number and transaction IDs will differ.

```bash
AGRI_LAB="$PWD/.fabric/test-run" bash fabric/start.sh --test
```

The test used one Linux host, three peers, one Raft ordering node and Java chaincode on the supply channel. The test host blocked network interface enumeration, so the test used a peer built from Fabric 2.5.17 with a local change to use the configured loopback address directly. The repository launcher fetches the official binary. Its full startup on a standard Linux host or Codespace and the Windows batch launcher remain to be verified in those environments.
