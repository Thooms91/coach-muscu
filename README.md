# Coach muscu

App de musculation (PWA) : séance proposée et pré-remplie, saisie en un tap, suivi des progrès.

- Hébergement : GitHub Pages (branche `main`, racine).
- Données : Supabase. `config.js` contient l’adresse et la clé publique `anon` ; les séances sont protégées par les règles RLS de la table `seances` (chaque compte ne voit que les siennes).
