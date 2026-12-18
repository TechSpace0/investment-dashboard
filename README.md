# Investment Dashboard

A JavaFX/Kotlin application for tracking and simulating financial investments.

## 🚀 Features

### Portfolio management
- **Tree view**: list of holders (PEA, CTO, etc.) and their investments
- **Full editing**: add, edit, delete holders and investments via dialogs
- **Real-time filtering**: instant search in the investment list
- **Detail view**: shows the properties of the selected item (amount, rate, fiscality, etc.)

### Chart
- **Time evolution**: line chart of the portfolio value over 10 years
- **Custom time axis** (`InstantAxis`): dates displayed as MM/yyyy
- **Multiple series**: one curve per holder + an aggregated total portfolio curve
- **Dynamic refresh**: the chart updates automatically on every change

### Simulation
- **Portfolio simulation** (`InvestmentSimulator`): projection over N years with monthly compound interest
- **Tax calculation**: applies taxes (social contributions, flat tax, etc.) on interest
- **CAGR**: annualized rate of return calculation
- **Savings simulator** (`SavingSimulator`): simulation with monthly contributions and a PEA-PME cap

### Bank statement import (CSV)
- **CSV parser** (`import/StatementCsvParser`): French bank statements (`;`/quotes, decimal comma, `DD/MM/YYYY` dates, `Debit`/`Credit` columns, UTF-8 or Windows-1252 encoding)
- **Reconstruction** (`import/StatementImporter`): separates invested capital (deposits/withdrawals) from gains (« INTÉRÊTS » lines), rebuilds the valuation history by chronological accumulation, with optional recalibration on a known current value
- **Menu File → Import Bank Statement (CSV)…**: picks the target holder (existing or new, default fiscality flat tax 30%) and updates the account line named after the holder
- **Menu File → Import Fortuneo Account (operations CSV)…** (`FortuneoOperationsParser` + `OperationsImporter`): for PEA/PEA-PME/CTO « historique des opérations » exports — « Achat Comptant » lines are aggregated by security into one investment line (gross amount, average price, first date), **fee/tax lines are ignored**; the **stock code is resolved at import from the label** via the provider (e.g. « QUADIENT » → `QDT.PA`); re-import is idempotent (lines found by name, symbol/valuations kept)

### Stock prices (Yahoo Finance, interchangeable provider)
- **`MarketDataProvider` interface** (`marketdata/`): `resolveSymbol` (ISIN or ticker) + `quote` (latest price + history). Provided implementation: `YahooFinanceProvider` (Yahoo chart API, **no key needed**, `.PA` suffix by default for Euronext Paris; injectable HTTP fetcher for tests)
- **`symbol` field** on each investment (e.g. `AI.PA` or `FR0000120073`); if empty, the code is **automatically resolved from the label** (`findSymbolByName`, reliable Euronext Paris + exact name match, e.g. « QUADIENT » → `QDT.PA`) then persisted on the line
- **Menu File → Update Prices (Yahoo)…** (`MarketDataService`): line value = invested × (latest price / price at the investment date), valuation point recorded, and if the rate is 0 it is initialized to the **historical CAGR** (future projection)

### Valuation over time
- **Valuation history** per investment (`ValuationPoint`: date, value, invested, note): gains = value − invested
- **Manual entry** (menu Edit → Add Valuation Point…) for accounts without an export (e.g. Fortuneo PEA/PEA-PME)
- Latest value and gain shown in the tree and the details panel; « (history) » curve on the chart

### Persistence
- **JSON save/load**: portfolio serialization via Jakarta JSON-B (Yasson)
- **Error handling**: explicit error messages on invalid files
- The `valuations` field is omitted from the JSON when empty

### Interface
- **Working menus**: File (New, Open, Open Recent, Import…, Update Prices, Save, Save As, Close, Quit), Edit (Add, Edit, Delete, Add Valuation Point, Simulate), Help (About)
- **Status bar**: shows the current application state

## 🛠 Technologies

| Technology | Version | Usage |
|------------|---------|-------|
| Kotlin | 2.4.20 | Main language |
| JavaFX | 27 | Graphical interface |
| Jakarta JSON-B | 3.0.3 | JSON serialization |
| Yasson | 3.0.5 | JSON-B implementation |
| Parsson | 1.1.9 | JSON-P implementation |
| Log4j | 2.26.1 | Logging |
| JUnit 5 | 5.12.2 | Unit tests |
| TestFX (+ Monocle) | 4.0.18 / 21.0.2 | Headless UI tests |
| Gradle | 9.8.0 | Build system |

## 📁 Project structure

```
src/main/kotlin/investment/dashboard/
├── Main.kt                          # Entry point
├── model/                           # Data models
│   ├── Investment.kt                #   Individual investment
│   ├── InvestmentHolder.kt          #   Container (Single/Multiple)
│   ├── Fiscality.kt                 #   Fiscality and taxes
│   ├── InvestmentPortfolio.kt       #   Alias List<InvestmentHolder>
│   └── Valuation.kt                 #   ValuationPoint + InvestmentValuation (history)
├── marketdata/                      # Stock prices (interchangeable provider)
│   ├── MarketDataProvider.kt        #   Interface + MarketQuote/PricePoint
│   ├── YahooFinanceProvider.kt      #   Yahoo Finance implementation (no API key)
│   └── MarketDataService.kt         #   Valuation/rate updates
├── import/                          # CSV import (bank statements + Fortuneo operations)
│   ├── StatementCsvParser.kt        #   Generic CSV parser (French banks)
│   ├── StatementImporter.kt         #   Statement -> invested/gains/history
│   ├── FortuneoOperationsParser.kt  #   Fortuneo operations history (PEA/CTO)
│   └── OperationsImporter.kt        #   Operations -> investment lines per stock
├── simulation/                      # Simulation engines
│   ├── SavingSimulator.kt           #   Monthly savings simulation
│   └── InvestmentSimulator.kt       #   Portfolio simulation with compound interest
├── repository/                      # Persistence and state management
│   ├── PortfolioRepository.kt       #   JSON save/load
│   ├── PortfolioManager.kt          #   Observable portfolio manager
│   └── JsonbAdapters.kt             #   JSON-B adapters (Instant, Duration)
└── ui/                              # User interface
    ├── InvestmentDashboardApp.kt    #   JavaFX application
    ├── InvestmentDashboardController.kt  # Main controller
    ├── TreeNode.kt                  #   Tree nodes (holder/investment)
    ├── InstantAxis.kt               #   Custom time axis
    ├── DateFormats.kt               #   Date display/parsing helpers
    ├── DialogInputs.kt              #   Shared dialog input helpers (amounts, rates)
    ├── InvestmentHolderDialog.kt    #   Holder create/edit dialog
    ├── InvestmentDialog.kt          #   Investment create/edit dialog
    ├── ValuationDialog.kt           #   Manual valuation point dialog
    ├── ImportSelection.kt           #   Import result (target holder)
    ├── ImportStatementDialog.kt     #   Bank statement import dialog
    └── ImportOperationsDialog.kt    #   Fortuneo operations import dialog

src/main/resources/ui/
└── investment_dashboard.fxml        # FXML layout

src/test/kotlin/investment/dashboard/
├── model/ModelTest.kt               # Model tests
├── simulation/SimulationTest.kt     # Simulation tests
├── repository/RepositoryTest.kt     # Repository and manager tests
├── import/                          # CSV import tests
├── marketdata/MarketDataTest.kt     # Provider/service tests
└── ui/                              # UI tests (TestFX) and formatting tests
```

## 🔧 Build & Run

### Prerequisites
- JDK 26+
- Gradle (included via wrapper)

### Build
```bash
./gradlew build
```

### Run the application
```bash
./gradlew run
```

### Run the tests
```bash
./gradlew test
```
UI tests run headless (TestFX + Monocle), no display required.

## 📊 Data model

```mermaid
erDiagram
    InvestmentHolder ||--o{ Investment : contains
    InvestmentHolder ||--|| Fiscality : has
    Fiscality ||--o{ Tax : includes

    InvestmentHolder {
        UUID id
        String name
        Int amount
        Instant opened
        Fiscality fiscality
    }

    Investment {
        UUID id
        String name
        Int amount
        Instant date
        Instant start
        Duration duration
        BigDecimal interestRate
    }

    Fiscality {
        List~Tax~ taxes
    }

    Tax {
        UUID id
        String name
        BigDecimal rate
    }
```

## 🧪 Tests

68 tests covering:
- Data models (properties, calculations)
- Simulations (compound interest, fiscality, CAGR, PEA-PME cap)
- JSON persistence (roundtrip, errors)
- The portfolio manager (add/remove, listeners)
- CSV imports and market data (with a fake provider, no network)
- The JavaFX interface via TestFX (window, menus, dialogs, tree filtering)

## 📝 JSON save format

```json
{
  "holders": [
    {
      "@type": "multiple",
      "id": "...",
      "name": "PEA",
      "opened": "2026-10-06T00:00:00Z",
      "fiscality": {
        "taxes": [
          { "id": "...", "name": "Social tax", "rate": 0.186 }
        ]
      },
      "investments": [
        {
          "id": "...",
          "name": "World ETF",
          "amount": 25300,
          "date": "2026-10-06T00:00:00Z",
          "start": "2026-10-06T00:00:00Z",
          "duration": "PT0S",
          "interest_rate": 0.08
        }
      ]
    }
  ],
  "valuations": [
    {
      "investment_id": "...",
      "points": [
        { "date": "2026-01-01T00:00:00Z", "value": 2335342, "invested": 2244273, "note": "INTERETS 2025" }
      ]
    }
  ]
}
```

`valuations` is optional (absent = no history).

## 🔮 Possible future improvements

- [x] Import from CSV/Excel (bank statements)
- [ ] OFX/QIF import
- [ ] Side-by-side comparison of several scenarios
- [ ] Export the chart as PNG/SVG
- [ ] Dark/light theme
- [ ] Embedded database (SQLite)
- [ ] REST API for real-time prices
- [ ] Performance notifications
