# Investment Dashboard

Application JavaFX/Kotlin pour le suivi et la simulation d'investissements financiers.

## 🚀 Fonctionnalités

### Gestion du portfolio
- **Visualisation en arbre** : liste des holders (PEA, CTO, etc.) et de leurs investissements
- **Édition complète** : ajout, modification, suppression de holders et d'investissements via des boîtes de dialogue
- **Filtrage en temps réel** : recherche instantanée dans la liste des investissements
- **Vue détaillée** : affichage des propriétés de l'élément sélectionné (montant, taux, fiscalité, etc.)

### Graphique
- **Évolution temporelle** : graphique en courbes de la valeur du portfolio sur 10 ans
- **Axe temporel personnalisé** (`InstantAxis`) : affichage des dates au format MM/yyyy
- **Séries multiples** : une courbe par holder + courbe agrégée du portfolio total
- **Mise à jour dynamique** : le graphique se rafraîchit automatiquement à chaque modification

### Simulation
- **Simulation de portfolio** (`InvestmentSimulator`) : projection sur N années avec intérêts composés mensuels
- **Calcul de la fiscalité** : application des taxes (prélèvements sociaux, flat tax, etc.) sur les intérêts
- **CAGR** : calcul du taux de rendement annualisé
- **Simulateur d'épargne** (`SavingSimulator`) : simulation avec versements mensuels et plafond PEA-PME

### Persistance
- **Sauvegarde/Chargement JSON** : sérialisation du portfolio via Jakarta JSON-B (Yasson)
- **Gestion d'erreurs** : messages d'erreur explicites en cas de fichier invalide

### Interface
- **Menus fonctionnels** : File (New, Open, Save, Save As, Close, Quit), Edit (Add, Edit, Delete, Simulate), Help (About)
- **Barre de statut** : affichage de l'état courant de l'application

## 🛠 Technologies

| Technologie | Version | Usage |
|-------------|---------|-------|
| Kotlin | 2.4.20 | Langage principal |
| JavaFX | 27 | Interface graphique |
| Jakarta JSON-B | 3.0.3 | Sérialisation JSON |
| Yasson | 3.0.5 | Implémentation JSON-B |
| Parsson | 1.1.9 | Implémentation JSON-P |
| Log4j | 2.26.1 | Logging |
| JUnit 5 | 5.12.2 | Tests unitaires |
| Gradle | 9.8.0 | Build system |

## 📁 Structure du projet

```
src/main/kotlin/investment/dashboard/
├── Main.kt                          # Point d'entrée
├── model/                           # Modèles de données
│   ├── Investment.kt                #   Investissement individuel
│   ├── InvestmentHolder.kt          #   Conteneur (Single/Multiple)
│   ├── Fiscality.kt                 #   Fiscalité et taxes
│   └── InvestmentPortfolio.kt       #   Alias List<InvestmentHolder>
├── simulation/                      # Moteurs de simulation
│   ├── SavingSimulator.kt           #   Simulation épargne mensuelle
│   └── InvestmentSimulator.kt       #   Simulation portfolio avec intérêts composés
├── repository/                      # Persistance et gestion d'état
│   ├── PortfolioRepository.kt       #   Sauvegarde/chargement JSON
│   ├── PortfolioManager.kt          #   Gestionnaire observable du portfolio
│   └── JsonbAdapters.kt             #   Adaptateurs JSON-B (Instant, Duration)
└── ui/                              # Interface utilisateur
    ├── InvestmentDashboardApp.kt    #   Application JavaFX
    ├── InvestmentDashboardController.kt  # Contrôleur principal
    ├── InstantAxis.kt               #   Axe temporel personnalisé
    └── Dialogs.kt                   #   Boîtes de dialogue (édition)

src/main/resources/ui/
└── investment_dashboard.fxml        # Interface FXML

src/test/kotlin/investment/dashboard/
├── model/ModelTest.kt               # Tests des modèles
├── simulation/SimulationTest.kt     # Tests des simulations
└── repository/RepositoryTest.kt     # Tests du repository et manager
```

## 🔧 Build & Run

### Prérequis
- JDK 26+
- Gradle (inclus via wrapper)

### Compiler
```bash
./gradlew build
```

### Lancer l'application
```bash
./gradlew run
```

### Lancer les tests
```bash
./gradlew test
```

## 📊 Modèle de données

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

20 tests unitaires couvrant :
- Les modèles de données (propriétés, calculs)
- Les simulations (intérêts composés, fiscalité, CAGR, plafond PEA-PME)
- La persistance JSON (roundtrip, erreurs)
- Le gestionnaire de portfolio (ajout/suppression, listeners)

## 📝 Format de sauvegarde JSON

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
  ]
}
```

## 🔮 Améliorations futures possibles

- [ ] Import depuis CSV/Excel (relevés bancaires)
- [ ] Comparaison de plusieurs scénarios côte à côte
- [ ] Export du graphique en PNG/SVG
- [ ] Thème sombre/clair
- [ ] Base de données embarquée (SQLite)
- [ ] API REST pour les cours en temps réel
- [ ] Notifications de performance
