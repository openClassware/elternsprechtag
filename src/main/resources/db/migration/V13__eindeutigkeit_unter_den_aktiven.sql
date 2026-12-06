-- V13: Eindeutigkeit gilt unter den AKTIVEN Stammdaten, ohne Rücksicht auf Groß- und
-- Kleinschreibung (Stammdatenpflege, #284).
--
-- Die Unique-Constraints der Baseline spannten über alle Zeilen. Seit es Stilllegen UND
-- Reaktivieren gibt, wäre ein Name oder Kürzel damit für immer verbrannt, und "5a" und "5A" wären
-- zwei verschiedene Klassen. Darum Teil-Indizes auf lower(...) where not stillgelegt — wie schon
-- beim Lehrauftrags-Tripel in V6.
--
-- Keine Datenbereinigung: Vor 1.0 gibt es keine produktiven Installationen. Wer eine Datenbank mit
-- Dubletten (z. B. "5a" und "5A") hat, muss sie vor dem Update bereinigen — sonst scheitert diese
-- Migration beim Anlegen der Indizes.
--
-- Die Namen der Baseline-Constraints vergibt Postgres selbst (<tabelle>_<spalte>_key).

alter table klassen drop constraint if exists klassen_name_key;
alter table faecher drop constraint if exists faecher_name_key;
alter table faecher drop constraint if exists faecher_short_name_key;

create unique index uq_klassen_name        on klassen (lower(name))        where not stillgelegt;
create unique index uq_faecher_name        on faecher (lower(name))        where not stillgelegt;
create unique index uq_faecher_short_name  on faecher (lower(short_name))  where not stillgelegt;
create unique index uq_lehrer_kuerzel      on lehrer  (lower(kuerzel))     where not stillgelegt;
