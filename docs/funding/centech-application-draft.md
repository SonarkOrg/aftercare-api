# Candidature Centech Accélération H2027 — brouillon de réponses

Rédigé le 2026-11-27 pour le propriétaire. **Brouillon : rien n'a été soumis.** Le propriétaire relit, complète
les `[À COMPLÉTER]` et soumet lui-même. Aucun courriel ni renseignement personnel du propriétaire n'est inscrit ici.

Étiquettes :
- **[confirmé]** : lu le 2026-11-27 sur centech.co, sur le formulaire cente.ch ou sur une page officielle ouverte.
- **[à vérifier]** : non écrit sur la page officielle, déduit, ou vu seulement en extrait de recherche. À confirmer
  avant de s'y fier.
- Preuves sur le problème : on garde les étiquettes de `docs/research/` : **[ouvert]** (page lue), **[extrait]**
  (résumé de moteur de recherche seulement), **[fournisseur]** (texte marketing ou auto-déclaré).

Documents sources : `docs/research/grants-and-funding.md` (§1.1), `docs/research/front-desk-pain-points.md`,
`docs/research/health-card-and-patient-access.md`, `docs/specs/checkin-and-patient-access-spec.md`,
`docs/specs/front-desk-roadmap.md`, `docs/compliance/README.md`.

---

## 1. Date limite et liens (confirmés le 2026-11-27)

| | |
|---|---|
| Fermeture de l'appel | **1er décembre 2026 à 9 h 00** [confirmé : centech.co/programme-acceleration/ et /en/acceleration-program/] |
| Présélection | 2 au 14 décembre 2026 [confirmé] |
| Entrevues de sélection | 15 et 16 décembre 2026 [confirmé]. Présentation de 10 minutes, questions comprises [confirmé, FAQ Centech] |
| Confirmation | 17 décembre 2026 [confirmé] |
| Cohorte | 10 février au 29 avril 2027, 12 semaines [confirmé] |
| Coût | Gratuit, sans prise d'équité, aucun droit sur la propriété intellectuelle [confirmé, page programme et FAQ] |
| Formulaire | https://cente.ch/apply/ACC-H2027 (titre « Postuler — Accélération- H2027 ») |
| Page du programme | https://centech.co/programme-acceleration/ |
| FAQ | https://centech.co/faq-du-centech/ |

Il reste environ 2,5 jours ouvrables (vendredi 27 novembre → mardi 1er décembre 9 h). **Ne pas viser la dernière
heure** : le formulaire a 10 étapes et demande une vidéo de pitch (voir §2).

## 2. Ce que le formulaire demande (lu sans s'identifier)

WebFetch et curl ont lu la page du formulaire sans blocage. Nous ne sommes **pas allés au-delà de l'étape 1**,
parce qu'elle exige le prénom, le nom et le courriel du fondateur (Centech envoie alors un lien de reprise). Donc :
**les limites de caractères, les champs obligatoires et les listes déroulantes des étapes 2 à 10 ne sont pas
connues** [à vérifier par le propriétaire en ouvrant le formulaire].

Les 10 étapes [confirmé] : 1 Identification · 2 Admissibilité · 3 Entreprise · 4 Équipe · 5 Traction · 6 Maturité ·
7 Pitch · 8 Engagements · 9 Référence · 10 Révision.

La page publie la liste des **71 questions** que reçoit l'assistant conversationnel optionnel (le formulaire
classique n'utilise pas l'IA, selon l'avis Loi 25 de la page) [confirmé]. Regroupées :

- **Identification / coordonnées** : prénom, nom, courriel, téléphone, rôle et titre du fondateur, adresse, ville,
  code postal, province, pays.
- **Admissibilité** : statut légal au Canada ; au moins un fondateur diplômé de l'ÉTS (case) ; date, territoire et
  statut d'incorporation ; type d'organisation ; disponibilité d'au moins un fondateur pour être présent en personne
  aux événements de la cohorte ; déjà participé à un autre accélérateur (si oui, quand et lequel).
- **Entreprise** : nom, site Web, description FR **et** EN, mission, domaine principal, secteurs, problème, solution,
  « unicité technique de la solution », modèle d'affaires.
- **Équipe** : fondateurs, nombre de cofondateurs, nombre d'ETP, « histoire d'origine de l'équipe et son adéquation
  avec la solution ».
- **Traction** : découverte client, revenus de produits à ce jour, revenus de services à ce jour, financement dilutif
  levé, financement non dilutif obtenu, autres programmes ou subventions, valorisation, taux de consommation de
  trésorerie annuel.
- **Maturité** : niveau de maturité du produit, état de validation précoce, type de protection de la PI, situation
  actuelle, auto-évaluation par thème (Modèle d'affaires, Compréhension du client et du marché, Financier, Juridique
  et PI, Équipe, Technologie).
- **Pitch** : adresse de la vidéo de pitch ; la page charge aussi un script de téléversement de deck
  (`deck_fichier.js`), donc un fichier de présentation est probablement demandé [à vérifier].
- **Engagements** : suivre le programme au complet ; participer aux entrevues ; présenter devant le jury ; **« Nous
  ne participons présentement à aucun autre programme d'accélération »** ; accord (consentement).
- **Référence** : comment avez-vous connu le Centech, source du bouche-à-oreille ; autre chose à savoir.
- **Champs Merck / MDSS** : conflits d'intérêts avec Merck ou le MDSS, équipe cible chez Merck, plans quant à un
  investissement Centech/MDSS, intérêt pour le programme MDSS et trois jalons. Le formulaire charge un script de
  champs conditionnels ; ces champs visent probablement seulement les candidats du Merck Digital Sciences Studio
  (opéré par Centech, axé santé préventive, biologiques et modèles de maladies 3D [extrait, communiqué Merck
  2026-03-13]) [à vérifier]. S'ils s'affichent : « Aucun conflit d'intérêts » et « Non applicable ».

## 3. Admissibilité — liste de contrôle

| Point | État | Source / remarque |
|---|---|---|
| Programme gratuit, sans équité, sans droit sur la PI | [confirmé] | Page programme, FAQ |
| Ouvert à tous, priorité deeptech, medtech, edtech | [confirmé] | Page programme |
| Critère : « réaliste et potentiel de commercialisation » | [confirmé] | Page programme |
| Critère : « **avancée technologique importante et/ou innovation brevetable** » | [confirmé] — **point faible**, voir §5.3 et §7 | Page programme |
| Critère : « secteurs distinctifs et vecteurs technologiques promus par le Centech » | [confirmé] — **point faible** : la FAQ cite en priorité automatisation et industrie 4.0, transport et logistique, télécom et microélectronique, énergie et environnement ; la santé n'y est pas, mais la page programme nomme le medtech | FAQ, page programme |
| Fondateur seul accepté | [confirmé] : la FAQ dit qu'on peut postuler sans équipe | FAQ |
| Incorporation exigée | [à vérifier] : le formulaire demande date, territoire et statut d'incorporation, sans dire si c'est obligatoire. La société existe depuis environ 2 ans : OK dans tous les cas | Formulaire |
| Diplômé de l'ÉTS exigé | [à vérifier] : c'est une case du formulaire, pas un critère publié | Formulaire |
| Présence en personne | [confirmé] : un fondateur doit être disponible en personne aux événements ; la FAQ recommande de venir physiquement aux ateliers et d'être à Montréal pendant les 12 semaines | Formulaire, FAQ |
| Temps disponible | [confirmé] : la FAQ recommande de ne pas travailler ni étudier à temps plein ailleurs. Heures du propriétaire : `[À COMPLÉTER]` | FAQ |
| Aucun autre programme d'accélération en cours | [confirmé] comme engagement à cocher. **Conséquence** : ne pas commencer District 3 Validation avant la réponse du Centech (17 déc.), voir §9 | Formulaire |
| Statut légal au Canada | [à vérifier] : champ demandé, valeur `[À COMPLÉTER]` | Formulaire |
| Pitch vidéo + deck | [à vérifier] : champ « Adresse de la vidéo de pitch » ; durée et format non connus | Formulaire |

## 4. Fiche d'identité (champs courts)

| Champ | Réponse proposée |
|---|---|
| Nom de l'entreprise | `[À COMPLÉTER]` (dénomination au REQ) |
| Nom du produit | Aftercare (nom de travail) `[À COMPLÉTER si un nom français est choisi]` |
| Site Web | `[À COMPLÉTER]` (aucun site public connu) |
| Date / territoire / statut d'incorporation | `[À COMPLÉTER]` (environ 2 ans ; fédéral ou Québec ; NEQ) |
| Type d'organisation | Société par actions à but lucratif |
| Domaine principal / secteurs | Medtech ; logiciel de santé (SaaS) pour cliniques |
| Nombre de cofondateurs | 1 |
| ETP | 0 employé ; le fondateur `[À COMPLÉTER : heures/semaine]` |
| Revenus de produits / de services à ce jour | 0 $ / 0 $ |
| Financement dilutif levé | 0 $ |
| Financement non dilutif obtenu | 0 $ `[À COMPLÉTER si autre chose]` |
| Valorisation | Aucune (pas de ronde) |
| Taux de consommation annuel | `[À COMPLÉTER]` (hébergement, outils ; probablement faible) |
| Autres programmes ou subventions | Aucun à ce jour `[À COMPLÉTER]` |
| Déjà participé à un accélérateur | Non `[À COMPLÉTER]` |
| Protection de la PI | Aucun brevet déposé. Code source propriétaire détenu par la société (droit d'auteur, secret commercial) `[À COMPLÉTER : confirmer que le code appartient à la société et non au fondateur personnellement]` |
| Maturité du produit | Prototype fonctionnel testé sur données fictives ; jamais déployé en clinique ; aucune donnée réelle de patient |
| Comment avez-vous connu le Centech | `[À COMPLÉTER]` |

## 5. Réponses rédigées

Longueurs visées : 80 à 200 mots, à couper si le formulaire impose une limite. Ton factuel. Aucun chiffre inventé.

### 5.1 Description de l'entreprise (FR)

> Nous développons un logiciel de suivi post-opératoire et d'accueil pour les petites et moyennes cliniques du Québec.
> Les patients répondent par un lien (sans compte ni mot de passe) à un suivi quotidien après une chirurgie et à un
> questionnaire avant leur rendez-vous ; l'équipe clinique voit les alertes, et l'accueil marque les arrivées en un
> geste. Le logiciel ne remplace pas le DMÉ ni l'agence de facturation : il enlève les appels, les relances et la
> ressaisie autour d'eux. Il est conçu dès le départ pour la Loi 25 et la Loi sur les renseignements de santé et de
> services sociaux (LRSSS), en français d'abord.

### 5.2 Description de l'entreprise (EN)

> We build post-operative follow-up and front-desk software for small and medium clinics in Quebec. Patients answer a
> daily follow-up after surgery and a pre-visit questionnaire through a link (no account, no password); the clinical
> team sees alerts, and reception marks arrivals in one action. It does not replace the clinic's EMR or billing
> agency: it removes the calls, chasing and re-typing around them. It is designed from the start for Quebec's Law 25
> and the health-information act (LRSSS), French first.

### 5.3 Mission

> Rendre le travail des secrétaires médicales et des infirmières plus simple, en enlevant des étapes plutôt qu'en en
> ajoutant, et donner aux patients le contrôle de leurs renseignements de santé (voir, télécharger, partager avec un
> proche, savoir qui les a consultés), dans le respect du rôle de la clinique, qui en reste la gardienne légale.

### 5.4 Le problème

> Au Québec, l'accueil d'une clinique est le point où tout se bloque. Dans une thèse de l'Université de Montréal
> (2025, 8 secrétaires médicales interrogées), l'inscription d'un patient prend 30 secondes normalement, mais 3 à
> 5 minutes quand la carte d'assurance maladie est expirée ou absente ou que les coordonnées ne sont plus à jour, pendant
> qu'un autre patient attend au téléphone. Les secrétaires décrivent des interruptions constantes par téléphone,
> courriel, télécopieur et au comptoir. Environ 400 000 rendez-vous médicaux sont manqués chaque année au Québec,
> sur 18 millions, et la plupart des confirmations se font encore par appel. Après une chirurgie, le suivi des
> premiers jours repose sur des appels manuels. Chaque outil ajouté à l'accueil (par exemple l'outil de triage
> obligatoire en GMF depuis avril 2026) a allongé les appels au lieu de les raccourcir.

Sources et étiquettes (à garder dans nos notes, pas forcément dans le formulaire) :
- Lespérance, thèse UdeM, juin 2025, pp. 88, 92, 101 [ouvert] — échantillon de 8, Montréal seulement.
- 400 000 rendez-vous manqués sur 18 M : CTV / Presse canadienne, 14 févr. 2025 [ouvert].
- Navig en GMF depuis le 1er avril 2026 et appels plus longs : Noovo, une clinique citée [ouvert].
- **Limite honnête** : aucune étude chronométrée des tâches de secrétaires de cliniques québécoises n'existe ; les
  cliniques de chirurgie, notre premier marché, n'ont **pas** été étudiées. Nous n'avons interrogé aucune clinique.

### 5.5 La solution

> Trois modules qui fonctionnent sans intégration gouvernementale :
> 1. **Suivi post-opératoire** : questionnaires quotidiens par lien (FHIR R4), règles d'alerte stockées comme données,
>    relance automatique d'un suivi manqué, alertes à l'équipe clinique.
> 2. **Préparation de visite et rendez-vous** : questionnaire avant le rendez-vous, rappels par courriel ou texto avec
>    consentement, file d'envoi fiable ; prévu ensuite : confirmer, annuler ou reporter par lien et combler une plage
>    libérée.
> 3. **Accueil** : un écran d'arrivées avec une seule boîte « taper ou scanner », Entrée pour marquer l'arrivée,
>    annulation par Ctrl+Z au lieu d'une confirmation ; rien ne bloque l'arrivée. En cours : lecture de la carte
>    d'assurance maladie par lecteur USB, recherche du dossier par NAM et création rapide d'un patient.
>
> Le dossier patient, le journal des accès et les rôles (administrateur, médecin, infirmière, accueil) existent déjà.
> Un espace patient (« Mon dossier ») et le partage avec un proche sont conçus mais pas construits.

### 5.6 Unicité technique de la solution

Version proposée (à garder honnête : aucune revendication de brevet ni d'IA) :

> Ce qui est difficile ici n'est pas l'interface, c'est de traiter des renseignements de santé à l'accueil sans créer
> de nouveaux risques :
> - **Retrouver un dossier par le numéro d'assurance maladie sans le conserver lisible.** Le NAM est chiffré
>   (AES-GCM, lié à la ligne de la base par des données authentifiées) et la recherche passe par un index aveugle à clé
>   dérivé de la clé de chiffrement. Nous avons démontré que le masque habituel (4 lettres + 2 chiffres), combiné à la
>   date de naissance et au sexe déjà en clair, permet de reconstituer le NAM complet sans la clé ; notre conception
>   n'affiche aucun caractère du NAM à l'accueil. Aucune image de carte ni contenu brut de code-barres n'est conservé.
> - **Lecteur de carte en mode clavier sans erreur de saisie.** Un lecteur USB « tape » le numéro ; une garde de saisie
>   distingue une rafale de lecteur d'une frappe humaine, empêche qu'un NAM finisse dans un champ de nom, de recherche
>   ou d'URL, et ne déplace jamais le curseur. Le format du code-barres RAMQ n'est pas publié : la saisie au clavier
>   fonctionne toujours, la lecture n'est qu'un accélérateur.
> - **Règles cliniques comme données.** Les questionnaires (sous-ensemble FHIR R4 Questionnaire) et les seuils d'alerte
>   sont des données versionnées, pas du code, pour qu'un clinicien puisse les valider et les modifier.
> - **Conformité LRSSS dès la conception** : refus par défaut de chaque route, journalisation de chaque lecture de
>   dossier, consentement aux messages « inconnu » par défaut, et une évaluation des facteurs relatifs à la vie privée
>   (EFVP) produit avec registre de risques que chaque clinique complète et signe.
> - **Envoi fiable** : file d'envoi (outbox) avec réservation atomique et verrous de tâches, pour qu'aucun message ne
>   parte deux fois même avec plusieurs serveurs.

**Note pour le propriétaire (ne pas copier dans le formulaire)** : chacune de ces techniques, prise seule, est connue
(chiffrement de champ, index aveugle, file d'envoi). La nouveauté est leur combinaison appliquée au NAM et à la LRSSS.
Nous ne connaissons **rien de brevetable**. Medesync (TELUS Santé) annonce déjà la lecture du code-barres de la carte
au comptoir ou à une borne, et la borne Omnimed reconnaît le patient par la carte [fournisseur]. Ne pas prétendre être
les seuls à lire la carte : la différence défendable est **ce que nous ne stockons pas** et la conception LRSSS.

### 5.7 Modèle d'affaires (hypothèse, non validée)

> **Hypothèse à valider** : abonnement mensuel par clinique (par site), sans frais par patient, avec les textos facturés
> au coût. Aucun prix n'a été testé auprès d'une clinique. Coût variable connu : un texto coûte environ 1,5 à 1,7 ¢ par
> segment chez Twilio Canada (tarif public, devise non indiquée). Une clinique pilote gratuite ou à prix réduit pendant
> 3 à 6 mois servira à mesurer le temps gagné avant de fixer un prix. Nous ne remplaçons pas le DMÉ et ne facturons
> jamais l'accès d'un patient à son dossier (gratuit selon le Collège des médecins).

Prix proposé : `[À COMPLÉTER après les entrevues de clinique — ne pas inventer de chiffre]`.

### 5.8 Compréhension du client et du marché

> **Clients visés** : d'abord les cliniques privées qui font du suivi après chirurgie (centres médicaux spécialisés,
> cabinets de spécialistes), puis les cliniques de médecine familiale. L'acheteur est le médecin propriétaire ou le
> gestionnaire ; l'utilisatrice quotidienne est la secrétaire médicale ; la personne responsable de la protection des
> renseignements signe l'EFVP.
>
> **Taille** : le Collège des médecins comptait 26 396 médecins inscrits au 31 décembre 2024 (environ 22 800 actifs,
> dont environ 47 % en médecine de famille et 51,5 % spécialistes). Omnimed, un seul DMÉ québécois, déclare 7 700
> utilisateurs, 250 établissements actifs et 18 900 rendez-vous par jour. Le nombre exact de cliniques et de centres
> médicaux spécialisés au Québec reste à établir.

Sources : Noovo, 28 janv. 2025, citant le CMQ [ouvert] ; omnimed.com/en/entreprise [fournisseur, ouvert] ;
environ 6 000 adjointes administratives médicales au Québec [extrait seulement — ne pas citer sans vérifier] ;
34 % des spécialistes pratiquent hors établissement, dont 39 % sans DMÉ (CMQ) [extrait seulement].
**Manque** : nombre de cliniques privées, de CMS et de GMF (la page quebec.ca des GMF, mise à jour le 15 janv. 2026,
ne donne pas de total). Ne pas calculer de « TAM » avant d'avoir ce chiffre et un prix validé.

### 5.9 Concurrence (faits sourcés seulement)

| Acteur | Ce qui est vérifié | Source |
|---|---|---|
| Omnimed | DMÉ québécois fondé en 1984 (Caduceus), 7 700 utilisateurs, 250 établissements, 18 900 rendez-vous/jour, environ 60 employés ; télécopie en ligne, télémédecine, e-consultation ; borne qui reconnaît le patient par la carte et montre les inscriptions en direct | omnimed.com/en/entreprise [fournisseur, ouvert] ; brochure borne 2025 [fournisseur] |
| Medesync (TELUS Santé) | DMÉ Web bilingue de gestion de clinique, facturation directe à la RAMQ, confirmations automatisées, identification du patient en scannant le code-barres de la carte à une borne ou à l'accueil | telus.com, page Medesync [fournisseur, ouvert] ; un avis Capterra (2 avis seulement) sur un lien difficile avec la prise de rendez-vous en ligne [ouvert dans notre recherche] |
| Kinlogix | Appartient à TELUS ; guide d'intégration avec Rendez-vous santé Québec | extrait seulement (guide RVSQ Kinlogix) |
| Petal (ex-PetalMD) | « Hub Patient », gestion des effectifs et horaires, facturation ; 97 000 professionnels de la santé ; siège social au Canada ; un « Orchestrateur de rendez-vous Petalmd » figurait dans une ancienne table de certification MSSS (2021) | petal-health.com/fr [fournisseur, ouvert] ; table MSSS [extrait] |
| Jane | Logiciel de gestion de clinique (North Vancouver) ; enregistrement autonome par code QR qui **ne marque pas** le rendez-vous comme « arrivé » : le personnel doit encore cliquer | jane.app/guide [ouvert] |

> **Notre position** : nous ne faisons pas concurrence au DMÉ. Les DMÉ couvrent dossier, agenda et facturation ; aucun
> de ceux que nous avons consultés n'annonce un suivi post-opératoire quotidien par lien ni une conception qui ne garde
> aucun caractère du NAM à l'accueil. Le risque est réel qu'un DMÉ ajoute ces fonctions ; notre réponse est de
> fonctionner à côté de n'importe quel DMÉ, sans intégration, et de viser d'abord le suivi post-opératoire.

Attention : « aucun n'annonce » veut dire « pas vu sur les pages consultées », pas « n'existe pas ». À dire tel quel
en entrevue.

### 5.10 Équipe et histoire d'origine

> Fondateur unique, `[À COMPLÉTER : nom, titre]`. `[À COMPLÉTER : formation, années d'expérience en logiciel, lien
> avec la santé ou les cliniques, pourquoi ce problème]`. Le fondateur a conçu et codé seul l'application actuelle
> (API Java/Spring Boot, PostgreSQL, interface Angular, bilingue fr-CA/en-CA), ses spécifications et la trousse EFVP.
> Il consacre `[À COMPLÉTER]` heures par semaine au projet. Nous cherchons, pendant le programme, un profil
> complémentaire (vente aux cliniques ou expérience en clinique) `[À COMPLÉTER : cofondateur ou conseiller visé ?]`.

Ne pas inventer d'expérience clinique, de conseiller ou de partenaire.

### 5.11 Traction (découverte client, revenus, autres programmes)

> Aucune clinique n'a encore été contactée, aucun revenu, aucun financement. Ce qui existe : un prototype fonctionnel
> (suivi, alertes, questionnaires, rendez-vous, dossier patient, journal d'accès, rôles, accueil « arrivée par nom »)
> testé sur données fictives ; une recherche documentaire sur le travail des secrétaires médicales au Québec et sur le
> cadre légal de la carte d'assurance maladie ; une EFVP produit (version 1.1) qui liste honnêtement ce qui manque
> avant toute donnée réelle. Première étape du programme : entrevues avec des secrétaires et une clinique pilote.

### 5.12 État de validation précoce / situation actuelle

> Problème validé seulement par la littérature (une thèse québécoise, presse, études étrangères), pas encore par nos
> propres entrevues. Solution au stade prototype (estimation : TRL 4-5, à confirmer) : elle fonctionne de bout en bout en
> environnement de test. Elle **ne doit pas** recevoir de vraies données de patients tant que les actions critiques de
> l'EFVP ne sont pas faites (rétention, contrats de sous-traitance, hébergement au Québec, exportation structurée,
> journalisation complète, validation clinique des questionnaires).

### 5.13 Les six mois suivants (jalons)

| Quand | Jalon mesurable |
|---|---|
| Déc. 2026 | Entrevue Centech ; appel au PARI-CNRC (conseiller) ; rencontre comptable (salaire, RS&DE/CRIC) |
| Janv. 2027 | 5 entrevues de secrétaires ou coordonnatrices de clinique de chirurgie ; liste de 10 cliniques cibles |
| Févr.-mars 2027 | Une clinique pilote d'accord par écrit pour un pilote **sans données réelles** jusqu'à la signature de l'EFVP par sa personne responsable ; chronométrage de référence des tâches d'accueil |
| Mars-avr. 2027 | Actions critiques de l'EFVP avant production (hébergement au Québec, rétention, exportation, journalisation, contrats) ; validation des questionnaires par un clinicien de la clinique pilote |
| Avr. 2027 (démo du programme) | Hypothèse de prix testée auprès d'au moins 5 cliniques ; décision sur la question « instrument médical » (Santé Canada) avec un avis externe |
| Mai 2027 | Début du pilote avec données réelles **seulement si** l'EFVP est signée |

### 5.14 Ce que nous attendons du Centech (intérêt pour le programme)

> 1. Des introductions à des cliniques et à des médecins pour trouver une clinique pilote.
> 2. Du mentorat sur la vente à des cliniques privées et sur le prix.
> 3. De l'aide pour la question réglementaire (logiciel instrument médical ou non, selon Santé Canada) et la
>    propriété intellectuelle.
> 4. Une structure et un rythme pour un fondateur seul, et la possibilité de rencontrer un profil complémentaire.
> 5. L'accompagnement d'un incubateur reconnu, qui est aussi une condition de certains programmes québécois
>    (par exemple le taux de 50 % du Programme Innovation).

### 5.15 Auto-évaluation (Modèle d'affaires, Client et marché, Financier, Juridique et PI, Équipe, Technologie)

Échelle inconnue [à vérifier]. Proposition honnête : Technologie = la plus forte ; Juridique = moyenne (cadre LRSSS
étudié, EFVP rédigée, pas de PI protégée, question « instrument médical » ouverte) ; Modèle d'affaires, Client et
marché, Financier, Équipe = faibles (aucune entrevue, aucun prix, aucun revenu, fondateur seul).

### 5.16 « Autre chose que nous devrions savoir ? »

> Nous avons volontairement choisi de ne pas utiliser d'IA ni de promettre ce que nous n'avons pas mesuré. Le contenu
> clinique des questionnaires est un gabarit tant qu'un clinicien ne l'a pas validé.

## 6. `[À COMPLÉTER]` — à remplir par le propriétaire

1. Prénom, nom, titre du fondateur ; téléphone et courriel (seulement dans le formulaire, jamais dans ce dépôt).
2. Adresse de la société, code postal.
3. Dénomination au REQ, NEQ, date et territoire d'incorporation (fédéral ou Québec).
4. Statut légal au Canada du fondateur.
5. Diplômé de l'ÉTS : oui ou non.
6. Heures par semaine sur le projet ; autre emploi ou études à temps plein ? (la FAQ recommande que non).
7. Disponibilité en personne au Centech du 10 février au 29 avril 2027.
8. Formation et expérience du fondateur ; lien avec la santé ; histoire d'origine.
9. Le code et la PI appartiennent-ils à la société ?
10. Taux de consommation annuel (dépenses).
11. Financement ou aide déjà reçus (même 0).
12. Accélérateur déjà suivi : oui ou non.
13. Site Web de la société (même une page simple aide).
14. Vidéo de pitch : enregistrer et téléverser (lien non répertorié) ; deck en PDF.
15. Comment le fondateur a connu le Centech.
16. Que s'est-il passé entre mai 2024 et octobre 2026 ? L'historique git montre du travail en 2024 puis une reprise
    en octobre 2026 ; un jury peut demander pourquoi.
17. Prix visé (seulement après des entrevues).

## 7. Questions que le jury posera, et réponses honnêtes

| Question probable | Réponse honnête |
|---|---|
| Où est l'avancée technologique ou l'innovation brevetable ? | Rien de brevetable à notre connaissance. L'apport technique : un traitement du NAM qui ne garde rien de lisible à l'accueil (index aveugle à clé, aucun caractère affiché, aucune image ni code-barres brut), et un cadre LRSSS appliqué dans le code. C'est de l'ingénierie appliquée, pas une percée. **C'est le critère le plus faible.** |
| Medesync et Omnimed lisent déjà la carte. Pourquoi vous ? | Oui [fournisseur]. Nous ne remplaçons pas le DMÉ ; nous ajoutons le suivi post-opératoire par lien et retirons des appels. Ce qui nous distingue à l'accueil, c'est ce que nous ne stockons pas. |
| Fondateur seul, sans équipe ? | Oui. Nous cherchons un profil vente/clinique pendant le programme ; un stagiaire Mitacs est envisagé pour l'étude chronométrée. |
| Aucune clinique contactée après 2 ans ? | Vrai. Le produit a été construit d'abord ; la découverte client commence maintenant. `[À COMPLÉTER : expliquer l'historique]` |
| Double saisie avec le DMÉ (agenda) ? | Risque reconnu. Sans intégration, chaque changement fait par un patient affiche « À reporter dans l'agenda » (un clic). L'intégration à un DMÉ est remise à plus tard : on choisira celui de la clinique pilote. |
| Est-ce un instrument médical (alertes de suivi) ? | Question ouverte, non tranchée. Nous demanderons un avis avant tout pilote réel. Ne pas affirmer que non. |
| Vie privée : prêt pour de vraies données ? | Non, et notre EFVP le dit. Les actions critiques sont listées (A-01, A-02, A-04, A-07, A-08, A-10, A-11, A-17, A-25, A-44, A-45, A-50, A-53, A-54, et pour nous A-13, A-14). |
| Marché trop petit (Québec, français) ? | Le Québec d'abord, parce que la LRSSS et la langue sont notre avantage. L'expansion ailleurs demanderait d'autres lois provinciales ; non étudiée. |
| Qui paie, combien ? | Hypothèse : abonnement par clinique. Aucun prix validé ; c'est un jalon du programme. |
| Pourquoi la santé, alors que le Centech priorise l'industrie 4.0, le transport, etc. ? | La page programme nomme le medtech parmi les priorités. Si le jury juge le projet hors cible, District 3 a un volet santé (§9). |
| Un fournisseur seul peut-il assurer la sécurité ? | Limite reconnue dans l'EFVP (aucune séparation des tâches) ; une revue externe et un test d'intrusion indépendant sont prévus avant la production. |

## 8. Points faibles (résumé)

1. **Critère technologique** : pas de brevet, pas d'IA, pas de matériel ; techniques connues combinées. Probabilité
   de présélection : faible à moyenne (jugement, pas un taux publié).
2. **Secteur** : la FAQ ne nomme pas la santé ; la page programme nomme le medtech.
3. **Aucune validation client**, aucun revenu, aucune lettre d'intention : ne rien laisser entendre d'autre.
4. **Fondateur seul**, heures inconnues.
5. **Produit non prêt pour des données réelles** (EFVP v1.1).
6. **Concurrents établis** qui lisent déjà la carte (Medesync, Omnimed).
7. **Question réglementaire « instrument médical » ouverte** ; contenu clinique non validé.
8. Écart dans l'historique de développement (2024 → 2026) à expliquer.

## 9. Plan de repli (avec dates)

| Option | Conditions | Dates | État |
|---|---|---|---|
| **Soumettre au Centech quand même** | Environ 1 jour de travail, gratuit | Avant le **1er déc. 2026, 9 h** ; réponse le 17 déc. | Recommandé, sans surpromettre |
| **District 3 (Concordia) Validation** | 12 semaines, environ 25 h/sem. par cofondateur, une séance de 3 h par semaine en personne, gratuit, sans équité, ouvert aux résidents du Québec, coaching santé ; « les équipes doivent avoir la capacité technique de construire la solution » (OK) | Candidatures ouvertes ; décision en 2 à 3 semaines ; date de la prochaine cohorte non publiée | [confirmé] district3.co/programs, 2026-11-27. Fondateur seul : non dit sur la page (notre brief : Validation convient à un fondateur seul, Launch & Grow exige 2 cofondateurs) |
| Ordre conseillé | L'engagement Centech dit « aucun autre programme **présentement** ». Postuler à District 3 n'est pas participer, mais ne pas **commencer** District 3 avant le 17 déc. Si le Centech refuse : postuler à District 3 le 17 ou 18 déc. (décision vers mi-janvier 2027). | 17 déc. 2026 → mi-janv. 2027 | [à vérifier] auprès du Centech si une candidature parallèle pose problème |
| CEIM, La base entrepreneuriale HEC, Dobson (McGill), « Catalyseur tech santé » | Incubateurs financés par Québec (annonce du 2026-06-17) | Contacter en décembre 2026 | Conditions [à vérifier] |
| Prochain appel du Centech | Inconnu | — | [à vérifier] |
| Lien avec le Programme Innovation (volet 1, 50 %) | Exige d'être accompagné par un incubateur **au dépôt**, un fondateur à temps plein (35 h+) et une mise de fonds privée ; le cadre finit le **31 mars 2027** | Déposer avant le 31 mars 2027 | Si la cohorte Centech commence le 10 févr., confirmer avec Investissement Québec qu'une acceptation compte comme « accompagné » [à vérifier] |

## 10. Liste de vérification avant de soumettre

- [ ] Ouvrir le formulaire, noter les limites de caractères et couper les réponses du §5.
- [ ] Remplir les `[À COMPLÉTER]` du §6.
- [ ] Vidéo de pitch (lien) et deck PDF ; aucun nom de patient, aucune vraie donnée, aucune capture avec un NAM.
- [ ] Captures d'écran seulement avec les données fictives du jeu de départ (`LocalDataSeeder`).
- [ ] Vérifier que rien ne dit « propriété » des données du patient : dire « contrôle ».
- [ ] Ne cocher « aucun autre programme d'accélération » que si c'est vrai à la date de soumission.
- [ ] Soumettre avant le **mardi 1er décembre 2026, 9 h 00** ; garder la confirmation.

---

## English summary

- **Deadline confirmed** on centech.co (FR and EN pages, read 2026-11-27): call closes **2026-12-01 at 9:00**;
  pre-selection Dec 2-14, interviews Dec 15-16 (10-minute pitch with Q&A), confirmation Dec 17, cohort 2027-02-10 to
  2027-04-29. Free, no equity, no IP rights taken.
- **Form** (cente.ch/apply/ACC-H2027): 10 steps; its 71 question labels are published on the first page and grouped
  in section 2. We did not go past step 1 because it requires the founder's name and e-mail, so character limits and
  required fields are unknown. A pitch video URL is asked; a deck upload seems likely. Merck/MDSS fields are probably
  conditional.
- **Eligibility**: solo founders may apply (FAQ); in-person availability is required; full-time work elsewhere is
  discouraged; the applicant must declare it is in no other accelerator. Selection asks for a "significant
  technological advance and/or patentable innovation", which is our weakest point. Health is named as medtech on the
  programme page but not in the FAQ's priority sectors.
- **Drafts** in section 5: descriptions (FR/EN), mission, problem (Quebec thesis, no-show figures), solution,
  technical uniqueness (keyed blind index for the NAM with no readable character kept, keyboard-wedge scan guard,
  FHIR rules as data, LRSSS-by-design, outbox), business model **as an unvalidated hypothesis**, market (CMQ physician
  counts, Omnimed vendor figures; clinic counts still missing), sourced competition (Omnimed, Medesync, Kinlogix,
  Petal, Jane), solo team with placeholders, traction = none, 6-month milestones, what we want from Centech.
- **Weak points**: no patentable or AI element, competitors already scan cards, no customer validation, solo founder,
  not ready for real patient data, open medical-device question.
- **Fallback**: District 3 Validation (confirmed free, about 25 h/week, weekly 3 h in person; decision in 2-3 weeks).
  Do not start it before Centech's answer on Dec 17. Then CEIM, HEC, Dobson, Catalyseur tech santé (terms unverified).
