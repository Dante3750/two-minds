#!/bin/bash
# Rebuilds a scratch database from the migrations and runs the SQL tests. Needs a local Postgres (PGHOST/PGPORT).
set -e
cd "$(dirname "$0")/.."
export PGUSER=${PGUSER:-postgres} PGHOST=${PGHOST:-/var/tmp/tmpg} PGPORT=${PGPORT:-54329}
psql -qX -d postgres -c "drop database if exists twominds_test" -c "create database twominds_test"
psql -qX -v ON_ERROR_STOP=1 -d twominds_test -f tests/stubs.sql
for f in migrations/*.sql; do psql -qX -v ON_ERROR_STOP=1 -d twominds_test -f "$f" || { echo "FAILED in $f"; exit 1; }; done
echo "migrations applied"
psql -qX -v ON_ERROR_STOP=1 -d twominds_test -f seed.sql
# translations are matched to questions, so apply them again now that the question bank is loaded
psql -qX -v ON_ERROR_STOP=1 -d twominds_test -f migrations/0014_question_lang_data.sql
psql -qX -v ON_ERROR_STOP=1 -d twominds_test -f migrations/0016_facts_data.sql
python3 tests/test_game.py
python3 tests/test_import.py
python3 tests/test_couple.py
python3 tests/test_news.py
python3 tests/test_account.py
python3 tests/test_replay.py
python3 tests/test_safety.py
python3 tests/test_friend_news.py
python3 tests/test_push.py
python3 tests/test_rematch.py
python3 tests/test_names.py
python3 tests/test_lang.py
python3 tests/test_lifeline.py
python3 tests/test_draw.py
python3 tests/test_draw_live.py
python3 tests/test_more.py
python3 tests/test_say_no.py
python3 tests/test_polish.py
python3 tests/test_social.py
python3 tests/test_games_more.py
python3 tests/test_new_games.py
python3 tests/test_v25.py
python3 tests/test_v26.py
python3 tests/test_games_cleanup.py
python3 tests/test_cards.py
python3 tests/test_cards_social.py
python3 tests/test_suggest.py
python3 tests/test_chat.py
