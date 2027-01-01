#!/usr/bin/env python3
"""검증한 서울·경기 누락 단지와 거래를 복원하는 psql 입력을 만든다."""

import argparse
import csv
from pathlib import Path


BASE = Path(__file__).resolve().parent
FIXTURES = BASE / "fixtures" / "seoul-gyeonggi-recovery-20270101"
DATA_FILES = {
    "COMPLEXES": "complexes.csv",
    "TRADE_IDENTITIES": "trade-identities.csv",
    "RECENT_SALES": "recent-apartment-sales.csv",
    "PRESALE_RIGHTS": "presale-rights.csv",
}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--apply", action="store_true", help="저장용 SQL을 만든다.")
    mode.add_argument("--zone-ids", action="store_true", help="대표 가격 재계산 대상 권역을 출력한다.")
    args = parser.parse_args()

    if args.zone_ids:
        with (FIXTURES / DATA_FILES["COMPLEXES"]).open(encoding="utf-8", newline="") as file:
            print(",".join(sorted({row["zone_id"] for row in csv.DictReader(file)})))
        return

    sql = (BASE / "restore_seoul_gyeonggi_complexes.sql").read_text(encoding="utf-8")
    for name, filename in DATA_FILES.items():
        payload = (FIXTURES / filename).read_text(encoding="utf-8").rstrip("\n")
        if "\\." in payload.splitlines():
            raise ValueError(f"COPY 종료 문자가 포함된 입력입니다: {filename}")
        sql = sql.replace(f"/* {name} */", payload)
    print(sql.replace("/* COMMIT_OR_ROLLBACK */", "COMMIT;" if args.apply else "ROLLBACK;"), end="")


if __name__ == "__main__":
    main()
