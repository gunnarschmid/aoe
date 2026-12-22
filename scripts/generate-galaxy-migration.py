#!/usr/bin/env python3
# Regenerates src/main/resources/db/migration/V2__galaxy_data.sql from the galaxy CSVs.
# Usage: python3 scripts/generate-galaxy-migration.py spec/datamodel/galaxy src/main/resources/db/migration/V2__galaxy_data.sql
# Only for a fresh database: once V2 has been applied anywhere, put data changes in a new migration instead.
import csv, sys
spec, out = sys.argv[1], sys.argv[2]
q = lambda s: "'" + s.replace("'", "''") + "'"
P = list(csv.DictReader(open(f"{spec}/planets.csv")))
D = list(csv.DictReader(open(f"{spec}/planet-distances.csv")))
L = ["-- Ashes of Empire: galaxy reference data.",
     "-- Generated from spec/datamodel/galaxy/planets.csv and planet-distances.csv; do not edit by hand.",
     "-- Cargo types: rulebook 6.35.", "",
     "INSERT INTO planet_template (planet_number, default_name, category, initial_owner_player_number,",
     "    initial_workforce, initial_production_rate, initial_pdu, initial_fighters, initial_transporters, map_x, map_y) VALUES"]
rows = []
for p in P:
    owner = p['initial_owner_player_number'] or 'NULL'
    rows.append(f"    ({p['number']}, {q(p['name'])}, {q(p['category'])}, {owner}, {p['workforce']}, {p['production_rate']}, "
                f"{p['pdu']}, {p['fighters']}, {p['transporters']}, {p['map_x']}, {p['map_y']})")
L.append(",\n".join(rows) + ";"); L.append("")
# distances, one INSERT per origin planet
for a in range(1, 41):
    vals = [f"({r['from_planet']}, {r['to_planet']}, {r['distance']})" for r in D if int(r['from_planet']) == a]
    L.append("INSERT INTO planet_distance (from_planet, to_planet, distance) VALUES " + ", ".join(vals) + ";")
L.append("")
cargo = [("C0","WORKFORCE",8),("C1","PDU",1),("C2","FP",4),("C3","OP",5),("C4","RP",2),
         ("C5","FUEL",40),("C6","ORE",50),("C7","RARE",20),("C8","FY",1),("C9","TY",1)]
L.append("INSERT INTO cargo_type (code, good, quantity_per_ship) VALUES")
L.append(",\n".join(f"    ({q(c)}, {q(g)}, {n})" for c,g,n in cargo) + ";")
open(out, "w").write("\n".join(L) + "\n")
print(len(P), "planets,", len(D), "distances")
