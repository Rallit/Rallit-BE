UPDATE match
SET same_gender_only = TRUE
WHERE id IN (SELECT match_id FROM match_match_type WHERE match_type IN ('MENS_DOUBLES', 'WOMENS_DOUBLES'));

UPDATE match_match_type
SET match_type = 'DOUBLES'
WHERE match_type IN ('MENS_DOUBLES', 'WOMENS_DOUBLES');
