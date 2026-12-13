INSERT INTO site_text (text_key, text_value) VALUES
    ('ui.ispunite_ovo_polje', 'Ispunite ovo polje.'),
    ('ui.odaberite_jednu_od_ponudenih_mogucnosti', 'Odaberite jednu od ponuđenih mogućnosti.'),
    ('ui.odaberite_datoteku', 'Odaberite datoteku.'),
    ('ui.najmanja_dopustena_vrijednost', 'Najmanja dopuštena vrijednost: '),
    ('ui.najveca_dopustena_vrijednost', 'Najveća dopuštena vrijednost: '),
    ('ui.unesite_valjanu_vrijednost', 'Unesite valjanu vrijednost.'),
    ('ui.prikazi_sljedeci_dan', 'Prikaži sljedeći dan');

UPDATE site_text SET text_value = 'Sve novosti '
WHERE text_key = 'news.procitajte_sve_novosti';
