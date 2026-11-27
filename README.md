# SastaDawa AI · Generic Medicine Saver Agent

HashStudioz AI Agents Hackathon 2026 · Healthcare track.

A patient uploads a photo of a prescription. Gemini reads the medicines, the app matches each one to a Jan Aushadhi
generic with the **same salt and strength** from the catalog, and shows the saving per medicine and in total.
The report can be downloaded as a PDF, emailed, or shared on WhatsApp.

```
sastadawa-api/   Spring Boot 3.5 · Java 21 · H2 · OpenPDF · Gemini REST   (port 8080)
sastadawa-ui/    React 19 · Vite · Tailwind 4                              (port 5173, proxies /api)
```

## Run

**Backend** (PowerShell):

```powershell
$env:GEMINI_API_KEY="your-key"
$env:GMAIL_USER="you@gmail.com"               # optional, for emailing the report
$env:GMAIL_APP_PASSWORD="your-app-password"   # optional
cd sastadawa-api
mvn spring-boot:run
```

**Frontend:**

```powershell
cd sastadawa-ui
npm install
npm run dev            # http://localhost:5173
npm run dev -- --host  # to open it from a phone on the same Wi-Fi
```

H2 console: http://localhost:8080/h2-console (JDBC URL `jdbc:h2:mem:sastadawa`, user `sa`).

Without `GMAIL_USER` the scan still completes; the report page says email is not set up and the PDF download still works.

## Gemini calls

Every scan sends the photo to Gemini; AI readings are not saved anywhere. A failed call is retried
(`GEMINI_RETRY_ATTEMPTS`, default 2) with a `GEMINI_TIMEOUT_MS` timeout (default 30 s). For the demo, keep a phone
hotspot ready, since there is no offline fallback.

## API

| Method | Path | Purpose |
|---|---|---|
| GET | `/api/health` | Agent online pill; whether Gemini and mail are configured |
| POST | `/api/scan` | multipart `image` (≤ 5 MB) + optional `email` → `{scanId}` |
| GET | `/api/scan/{id}/stream` | SSE: one event per step, then `done` or `error` (replays history for late subscribers) |
| GET | `/api/scan/{id}/result` | 200 report · 202 still running · 422 `{message}` if it failed |
| GET | `/api/scan/{id}/report.pdf` | A4 PDF report |
| POST | `/api/scan/{id}/email` | `{email}` → (re)send the PDF |
| GET | `/api/scans` | Reports from this server session |
| GET | `/api/medicines?q=&category=` | Catalog search |
| POST / PUT / DELETE | `/api/medicines[/{id}]` | Add / edit / delete a catalog row |
| POST | `/api/medicines/upload` | multipart `file` (CSV) + `replace=true|false` |

## Matching rules (safety)

A generic is suggested only when **all four** match the catalog; otherwise the row shows "No generic found".

| Check | Rule |
|---|---|
| Same salt | normalised: case, spaces, `+` order, salt-form words (`Pantoprazole Sodium` → `pantoprazole`), synonyms (`Clavulanate` → `Clavulanic`) |
| Same strength | `40 mg` = `40mg`, `500mg + 125mg` = `625mg`; a bare `500` (unit not written) matches `500mg`; 20mg ≠ 40mg |
| Same dosage form | Tablet / Capsule / Syrup / Suspension / Injection / Drops / Cream …, read from `Tab.` `Cap.` `Syp.`. If the prescription writes no form, the match is kept but flagged "Form not written · confirm with pharmacist" |
| Same release type | plain (IR) ≠ SR/ER/XR/CR/OD (extended) ≠ DR/EC (delayed) ≠ MR. Taken from the AI or from the name (`Glycomet SR 500`). Blank = plain |

- Fallback: an exact brand-name match, only if the salt, strength, form and release type the AI read do not contradict the catalog.
- Crossed-out medicines are skipped (prompt rule).
- Generic names, prices and drug codes come only from `medicines.csv` / the catalog, never from the AI.
- Totals add up matched medicines only. Every screen and the PDF carry the "confirm with your doctor or pharmacist" note.
- Not checked by the app: manufacturer quality (relies on the Jan Aushadhi scheme — PMBI states WHO-GMP suppliers and
  NABL batch testing; confirm the wording on janaushadhi.gov.in) and expiry date (checked on the pack at purchase).

## Catalog CSV

```
brandName,manufacturer,salt,strength,form,release,pack,category,brandMrp,genericName,genericMrp,drugCode
Pan 40,Alkem,Pantoprazole,40mg,Tablet,IR,Strip of 15,Gastro,230,Pantoprazole 40,25,
Glycomet SR 500,USV,Metformin,500mg,Tablet,SR,Strip of 15,Diabetes,90,Metformin SR 500,15,
```

`form` is required; `release` defaults to `IR`.

The 11 rows in `sastadawa-api/src/main/resources/medicines.csv` use **sample prices** (the UI designs' values, plus a sample Glycomet SR row).
Replace them with real MRPs and drug codes from the official Jan Aushadhi product list before the demo
(Catalog page → Upload CSV, or edit the file).

## Tests

```powershell
cd sastadawa-api; mvn test        # matching, savings maths, Gemini JSON parsing, PDF generation
cd sastadawa-ui;  npm run build
```
