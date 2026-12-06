# Используемые библиотеки

| Библиотека | Назначение | Лицензия |
|---|---|---|
| OpenJFX (JavaFX) | графический интерфейс, печать | GNU GPL v2 с Classpath Exception |
| Apache POI | файлы Excel и Word | Apache License 2.0 |
| Jackson Databind | JSON | Apache License 2.0 |
| Logback | журналирование | EPL 1.0 или LGPL 2.1 (на выбор) |
| SLF4J | интерфейс журналирования | MIT |
| Apache Log4j API (через мост в SLF4J, зависимость POI) | сообщения POI | Apache License 2.0 |
| JUnit 5 | тесты (в поставку не входит) | EPL 2.0 |

В выпуски (установщик, переносимая версия, образ Docker) входит среда выполнения OpenJDK. Для выпусков, собранных в GitHub Actions, это Eclipse Temurin (GNU GPL v2 с Classpath Exception). Публичные выпуски лучше собирать там, а не на своём компьютере, чтобы состав среды был известен.