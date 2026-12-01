# AgriIrrig

AgriIrrig helps farmers decide when to irrigate a parcel using soil moisture readings and crop water requirements.

## Build and run

For Windows setup and demo commands, see [Run the demo on Windows](#run-the-demo-on-windows).

Use JDK 17 or later and Maven 3.6.3 or later. The build targets Java 17.

Run these commands from the project root:

```sh
mvn clean verify
java -jar parcel-service/target/parcel-service-0.1.0-SNAPSHOT.jar
```

The parcel service starts on port `8080`. It stores parcels in `data/parcels.mv.db` relative to the working directory. Start it from the same directory to keep using the same data.

## Parcel API

Swagger UI is available at `http://localhost:8080/swagger-ui.html`. The OpenAPI JSON is at `http://localhost:8080/v3/api-docs`.

| Method | Path | Result |
| --- | --- | --- |
| `GET` | `/api/parcels` | List parcels |
| `POST` | `/api/parcels` | Create a parcel and return `201 Created` with its URL in `Location` |
| `GET` | `/api/parcels/{id}` | Fetch a parcel |
| `PUT` | `/api/parcels/{id}` | Replace a parcel's fields |
| `DELETE` | `/api/parcels/{id}` | Delete a parcel and return `204 No Content` |

Create a parcel:

```sh
curl --request POST http://localhost:8080/api/parcels \
  --header 'Content-Type: application/json' \
  --data '{"name":"North field","areaHectares":2.5,"cropCode":"TOMATO","location":"Nabeul"}'
```

`PUT` uses the same four fields. Text fields must be non-blank, and the area must be positive with up to four decimal places. Invalid data returns `400 Bad Request`, and a missing parcel ID returns `404 Not Found`.

## Soil moisture gRPC API

After building, start the soil moisture service from the project root in a separate terminal.

```sh
java -jar soil-moisture-service/target/soil-moisture-service-0.1.0-SNAPSHOT.jar
```

The service listens on port `9090` and stores readings in `data/soil-moisture.mv.db` relative to the working directory. It uses the numeric parcel ID from the parcel API. The RPCs are defined in [soil_moisture.proto](soil-moisture-service/src/main/proto/soil_moisture.proto).

If port `9090` is in use, append `--grpc.server.port=9091` to the launch command and use `localhost:9091` in the examples below.

Use `grpcurl` to submit a reading, fetch the latest reading, and stream three simulated readings. Substitute your parcel ID for `1`.

```sh
grpcurl -plaintext -d '{"parcelId":"1","moisturePercent":28.5}' \
  localhost:9090 agriirrig.moisture.v1.SoilMoistureService/RecordReading

grpcurl -plaintext -d '{"parcelId":"1"}' \
  localhost:9090 agriirrig.moisture.v1.SoilMoistureService/GetLatestReading

grpcurl -plaintext -d '{"parcelId":"1","count":3}' \
  localhost:9090 agriirrig.moisture.v1.SoilMoistureService/SimulateReadings
```

The server timestamps each reading and saves simulated readings as it streams them, about one per second. Simulated readings range from 20% to 40% moisture. A parcel ID must be positive, a reading must include a moisture percentage from 0 to 100, and a simulation must request 1 to 20 readings. Invalid requests return `INVALID_ARGUMENT`. Looking up a parcel with no readings returns `NOT_FOUND`.

## Crop SOAP API

After building, start the crop service from the project root in a separate terminal.

```sh
java -jar crop-service/target/crop-service-0.1.0-SNAPSHOT.jar
```

The SOAP 1.1 endpoint is `http://localhost:8081/ws`. Download the WSDL at `http://localhost:8081/ws/crops.wsdl` and the XSD at `http://localhost:8081/ws/cropSchema.xsd`. The service stores its catalog in `data/crops.mv.db` relative to the working directory. [XSD source](crop-service/src/main/resources/crops.xsd)

| Operation | Result |
| --- | --- |
| `GetCrop` | Crop code and name |
| `GetWaterRequirements` | Crop code and daily water requirement in millimeters per day |

Both operations accept the `cropCode` used by the parcel API and match it case-insensitively. An invalid or unknown code returns a SOAP client fault. The catalog starts with `TOMATO` (5.00 mm/day) and `WHEAT` (4.00 mm/day). These are illustrative values for the demo.

The following commands call both operations for `TOMATO`.

```sh
for operation in GetCrop GetWaterRequirements; do
  curl --silent --show-error http://localhost:8081/ws \
    --header 'Content-Type: text/xml; charset=UTF-8' \
    --header 'SOAPAction: ""' \
    --data-binary @- <<SOAP
<soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/"
               xmlns:crop="urn:agriirrig:crops:v1">
  <soap:Body>
    <crop:${operation}Request>
      <crop:cropCode>TOMATO</crop:cropCode>
    </crop:${operation}Request>
  </soap:Body>
</soap:Envelope>
SOAP
  printf '\n'
done
```

## Irrigation recommendation API

Start the parcel, soil moisture, and crop services using the commands above. Then start the irrigation service from the project root in a fourth terminal.

```sh
java -jar irrigation-service/target/irrigation-service-0.1.0-SNAPSHOT.jar
```

The irrigation API listens on port `8082` and stores recommendations in `data/recommendations.mv.db`. It uses the three upstream services on their default ports. If you changed a port, set `irrigation.upstreams.parcel-base-url`, `irrigation.upstreams.soil-moisture-target`, or `irrigation.upstreams.crop-soap-url` when launching the irrigation service.

| Method | Path | Result |
| --- | --- | --- |
| `POST` | `/api/recommendations` | Generate and save a recommendation. Returns `201 Created` with the result URL in `Location`. |
| `GET` | `/api/recommendations/{id}` | Retrieve a saved recommendation. |
| `GET` | `/api/recommendations?parcelId=1` | List saved recommendations for a parcel, newest first. |

Create a parcel and record a moisture reading for it before requesting a recommendation. Substitute the parcel’s ID for `1`.

```sh
curl --include http://localhost:8082/api/recommendations \
  --header 'Content-Type: application/json' \
  --data '{"parcelId":1}'

curl 'http://localhost:8082/api/recommendations?parcelId=1'
```

The demo recommends one day’s crop water requirement if the latest soil moisture reading is below 30%. It calculates liters as the daily requirement in millimeters × parcel area in hectares × 10,000. For example, 5 mm over 2.5 hectares is 125,000 liters. At 30% or above, it recommends zero liters. Each result stores the input values, reading ID and timestamp, calculation time, and an explanation.

Invalid IDs return `400`. An unknown parcel or recommendation returns `404`. A parcel with no moisture reading or no matching crop in the catalog returns `422`. An upstream failure returns `502`. Failed creation requests save no recommendation.

## Gateway and end-to-end demo

Run `mvn clean verify` from the project root. Start each JAR in a separate terminal from that same directory.

```sh
java -jar parcel-service/target/parcel-service-0.1.0-SNAPSHOT.jar
java -jar soil-moisture-service/target/soil-moisture-service-0.1.0-SNAPSHOT.jar
java -jar crop-service/target/crop-service-0.1.0-SNAPSHOT.jar
java -jar irrigation-service/target/irrigation-service-0.1.0-SNAPSHOT.jar
java -jar gateway-service/target/gateway-service-0.1.0-SNAPSHOT.jar
```

Open `http://localhost:8083` for the French web UI. The gateway serves the page and forwards `/api/parcels` and `/api/recommendations`, including their subpaths, to ports `8080` and `8082`. If those ports changed, set `gateway.upstreams.parcel-base-url` or `gateway.upstreams.irrigation-base-url` when launching the gateway.

1. In **Nouvelle parcelle**, create a parcel named `Parcelle nord` with an area of `2.5` hectares, crop code `TOMATO`, and location `Nabeul`. The UI selects the new parcel and displays its ID.
2. In a terminal with `grpcurl`, copy that ID into `parcel_id` and simulate three readings. Wait for the stream to finish so the recommendation uses the last reading.

   ```sh
   parcel_id=1
   grpcurl -plaintext -d "{\"parcelId\":\"${parcel_id}\",\"count\":3}" \
     localhost:9090 agriirrig.moisture.v1.SoilMoistureService/SimulateReadings
   ```

3. Select **Calculer la recommandation**. The recommendation service combines the parcel’s area, the latest gRPC reading, and the crop’s SOAP water requirement. The result and its explanation appear above the saved history.
4. To demonstrate both outcomes with fixed inputs, record a reading of `25` and calculate again. For 2.5 hectares of tomato, the UI will show **Irriguer** and `125 000 L`. Repeat with `35` to see **Ne pas irriguer** and `0 L`.

   ```sh
   moisture=25
   grpcurl -plaintext -d "{\"parcelId\":\"${parcel_id}\",\"moisturePercent\":${moisture}}" \
     localhost:9090 agriirrig.moisture.v1.SoilMoistureService/RecordReading
   ```

5. Reload the page and select the same parcel to see the saved recommendations, newest first.

## Run the demo on Windows

Install [Git for Windows](https://git-scm.com/download/win), a [JDK 17 or later](https://adoptium.net/), and [Apache Maven 3.6.3 or later](https://maven.apache.org/install.html). For the soil moisture demo, download the Windows build of [grpcurl](https://github.com/fullstorydev/grpcurl/releases). Add `grpcurl.exe` to your `PATH`. Open a new PowerShell window after setting up the tools.

With access to the GitHub repository, clone and build the project from PowerShell.

```powershell
git clone https://github.com/Mohigdoura/AgriIrrig.git
Set-Location AgriIrrig
java -version
mvn -version
mvn clean verify
```

Run each line below in a separate PowerShell tab opened in the project root.

```powershell
java -jar .\parcel-service\target\parcel-service-0.1.0-SNAPSHOT.jar
java -jar .\soil-moisture-service\target\soil-moisture-service-0.1.0-SNAPSHOT.jar
java -jar .\crop-service\target\crop-service-0.1.0-SNAPSHOT.jar
java -jar .\irrigation-service\target\irrigation-service-0.1.0-SNAPSHOT.jar
java -jar .\gateway-service\target\gateway-service-0.1.0-SNAPSHOT.jar
```

Open [the web app](http://localhost:8083), then create a `TOMATO` parcel with an area of `2.5` hectares. In another PowerShell tab, replace `'1'` with the displayed parcel ID. The commands send JSON to `grpcurl` through standard input.

```powershell
$parcelId = '1'
$soilService = 'agriirrig.moisture.v1.SoilMoistureService'
@{ parcelId = $parcelId; count = 3 } | ConvertTo-Json -Compress |
    grpcurl -plaintext -d '@' localhost:9090 "$soilService/SimulateReadings"
```

When the stream finishes, click **Calculer la recommandation**. To see the dry and wet outcomes, run the command below with `25`, calculate again, then change `25` to `35`, rerun the command, and calculate once more.

```powershell
@{ parcelId = $parcelId; moisturePercent = 25 } | ConvertTo-Json -Compress |
    grpcurl -plaintext -d '@' localhost:9090 "$soilService/RecordReading"
```

The UI shows **Irriguer** and `125 000 L` at 25%, then **Ne pas irriguer** and `0 L` at 35%. Reload the page and select the same parcel to see the saved history.

## Project stages

| Part | Deliverable |
| --- | --- |
| 1 | Maven parent and runnable Spring Boot 3 parcel service |
| 2 | Parcel CRUD, OpenAPI, and parcel storage |
| 3 | gRPC soil moisture storage, latest reading lookup, and simulated streaming |
| 4 | SOAP crop lookup and water requirements with an XSD and WSDL |
| 5 | Irrigation recommendations using the gRPC and SOAP services, with saved results and explanations |
| 6 | Spring Cloud Gateway, French web UI, and an end-to-end demo |

Each business service will own its storage. The local demo will use a separate file-backed H2 database for each service.
