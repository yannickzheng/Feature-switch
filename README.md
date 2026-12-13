# Projet POTS - Feature Toggles

Simulation simple d'un service téléphonique (POTS) en Java utilisant des feature toggles, pour étudier les tests d'intégration et le pairwise testing.

## Ce qui est fait

- Socle POTS : `Phone`, `PhoneState`, `Switchboard`, `FeatureFlags` + tests de base (`PotsTest`)
- **F2 (Call Forwarding on Busy)** : renvoi sur occupation, renvoi en cascade et détection de boucles (`F2CallForwardingOnBusyTest`)
- **F3 (Call Waiting)** : signal de double appel, mise en attente (`ON_HOLD`) et bascule via `flash()` (`F3CallWaitingTest`)
- Test d'intégration **F2 + F3** montrant le conflit entre les deux features (`F2F3IntegrationConflictTest`)

## Reste à faire

- Implémenter les autres features prévues dans `Feature.java` (`F1_CFU`, `F4_TWC`, `F5_OCS`, `F6_TCS`, `F7_CND`, `F8_AR`)
- Mettre en place les campagnes de tests (pairwise, incrémental, exhaustif) et analyser les résultats

## Lancer les tests

```bash
mvn test
```

Pour lancer uniquement le test de conflit F2 / F3 :

```bash
mvn test -Dtest=F2F3IntegrationConflictTest
```

## Couverture de code et Javadoc

`mvn test` génère aussi un rapport de couverture JaCoCo (même moteur qu'EclEmma) :
ouvrir `target/site/jacoco/index.html`.

Pour générer la documentation Javadoc HTML (`target/reports/apidocs/index.html`) :

```bash
mvn javadoc:javadoc
```
