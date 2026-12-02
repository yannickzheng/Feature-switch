# POTS & Feature Toggles – Tests d'Intégration

Simulation Java d'un service téléphonique de base (**POTS – Plain Old Telephone Service**) enrichi par **Feature Toggles** afin d'étudier expérimentalement la détection des conflits d'interaction (*Feature Interaction Problem*) via le **Pairwise Testing** vs l'intégration incrémentale classique.

## Structure du projet

```text
pots-feature-toggles/
├── pom.xml
└── src/
    ├── main/java/pots/
    │   ├── Feature.java       # Catalogue des 8 fonctionnalités (F1 à F8)
    │   ├── FeatureFlags.java  # Interrupteurs booléens (true/false + bitmask)
    │   ├── PhoneState.java    # Les 8 états d'un téléphone (IDLE, DIAL_TONE, RINGING, ON_HOLD...)
    │   ├── Phone.java         # Téléphone indépendant (aucune référence vers d'autres Phone)
    │   └── Switchboard.java   # Central téléphonique orchestrant POTS et les flags
    └── test/java/pots/
        ├── PotsInvariants.java              # Règles de non-régression POTS réutilisables
        ├── PotsTest.java                    # Tests unitaires et non-régression de POTS seul
        ├── F2CallForwardingOnBusyTest.java  # Tests unitaires et non-régression de F2 (CFB)
        ├── F3CallWaitingTest.java           # Tests unitaires et non-régression de F3 (CW)
        └── F2F3IntegrationConflictTest.java # Démonstration Pairwise du conflit F2 vs F3
```

## État d'avancement

- [x] **Phase 1 – Socle POTS** (`Phone`, `PhoneState`, `Switchboard`, `FeatureFlags`) + tests de non-régression
- [x] **Phase 2 – Objectif Présentation avant Noël** :
  - [x] **F2 – Call Forwarding on Busy (CFB)** : renvoi sur occupation, cascade, anti-boucle (`B -> C -> B`) et anti-auto-appel (`A -> B -> A`)
  - [x] **F3 – Call Waiting (CW / Double appel)** : signal de double appel, mise en attente (`ON_HOLD`) et bascule va-et-vient via `FLASH`
  - [x] **Conflit d'intégration F2 + F3** : mise en évidence automatique par test Pairwise (`F2_CFB=true, F3_CW=true`)
- [ ] **Phase 3 – Développement de F1, F4, F5, F6, F7, F8**
- [ ] **Phase 4 & 5 – Campagnes Pairwise vs Classique vs Exhaustive ($2^8 = 256$) et Rapport final**

## Commandes de test (Maven)

```bash
# Exécuter toute la suite (POTS + F2 + F3 + détection du conflit F2/F3) :
mvn test

# Exécuter uniquement la démonstration du conflit F2 vs F3 :
mvn test -Dtest=F2F3IntegrationConflictTest

# [Démo Live Soutenance] Faire échouer volontairement JUnit en rouge sur le conflit F2 vs F3 :
mvn test -Dtest=F2F3IntegrationConflictTest -Ddemo.failOnConflict=true
```
