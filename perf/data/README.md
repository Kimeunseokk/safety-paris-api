# perf/data 출처와 라이선스

성능 측정용 데이터 생성(`perf/generate_seed.py`)에 쓰는 작은 CSV입니다. 공개 원본에서 필요한 부분만 걸렀고, 거른 조건은 [`perf/README.md`](../README.md)에 있습니다. 모두 2026-12-01에 내려받은 원본으로 만들었습니다.

| 파일 | 원본 | 라이선스 |
|---|---|---|
| `ssmsi_paris_vols_sans_violence_2016_2025.csv` | 프랑스 내무부 통계국(SSMSI), *Bases statistiques communale, départementale et régionale de la délinquance enregistrée par la police et la gendarmerie nationales* (2026-07-09 갱신) | Licence Ouverte 2.0 (Etalab) |
| `idfm_paris_station_validations_2024.csv` | Île-de-France Mobilités, *Historique des données de validation sur le réseau ferré (2015-2025)* 중 2024년 + *Référentiel des arrêts : Zones d'arrêts* (2026-12-01 갱신) | **ODbL** (검표 데이터에서 만든 데이터베이스) |
| `idfm_paris_arrondissement_bbox.csv` | Île-de-France Mobilités, *Référentiel des arrêts : Zones d'arrêts* (2026-12-01 갱신) | Licence Ouverte 2.0 (Etalab) |

## 출처 표기

- 범죄 통계: « Ministère de l'Intérieur – SSMSI, Bases statistiques communale, départementale et régionale de la délinquance enregistrée par la police et la gendarmerie nationales, mise à jour du 9 juillet 2026 » — https://www.data.gouv.fr/datasets/bases-statistiques-communale-departementale-et-regionale-de-la-delinquance-enregistree-par-la-police-et-la-gendarmerie-nationales
- 검표 데이터: « Île-de-France Mobilités – Historique des données de validation sur le réseau ferré (2015-2025) » — https://data.iledefrance-mobilites.fr/explore/dataset/histo-validations-reseau-ferre/
- 정류 구역: « Île-de-France Mobilités – Référentiel des arrêts : Zones d'arrêts, mise à jour du 1er décembre 2026 » — https://data.iledefrance-mobilites.fr/explore/dataset/zones-d-arrets/

## ODbL 안내 (`idfm_paris_station_validations_2024.csv`)

이 파일은 Île-de-France Mobilités의 검표 데이터(ODbL)에서 만든 데이터베이스이므로 **Open Database License (ODbL) v1.0**으로 제공합니다 — https://opendatacommons.org/licenses/odbl/1-0/

- 이 파일을 쓰거나 고쳐서 공개할 때는 위 출처를 표기하고, 고친 데이터베이스도 ODbL로 공개해야 합니다.
- ODbL은 이 데이터 파일에만 적용됩니다. 저장소의 다른 코드에는 적용되지 않습니다.
- Licence Ouverte 2.0 파일은 출처와 마지막 갱신일을 표기하면 자유롭게 쓸 수 있습니다 — https://www.etalab.gouv.fr/licence-ouverte-open-licence
