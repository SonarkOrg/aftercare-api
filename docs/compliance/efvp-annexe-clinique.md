# EFVP — Annexe de la clinique (gabarit à remplir)

**À remplir, décider et signer par la clinique.** Ce gabarit complète le volet produit (`efvp-produit.md`). Ensemble,
ils forment l'EFVP de la clinique au sens de la LRSSS art. 106. Rien n'est coché d'avance : chaque réponse est une
décision de la clinique. Une réponse laissée vide veut dire « non décidé »; la fonction visée reste désactivée.

> Ce gabarit n'est pas un avis juridique. En cas de doute sur un point de droit, consultez un conseiller juridique.
> La loi n'exige ni évaluateur externe, ni approbation, ni dépôt de l'EFVP auprès de la CAI ou du ministre; elle exige
> que l'organisme la réalise avant l'acquisition (art. 106) et pourra vous la demander lors d'une inspection
> (art. 115-116). Conservez ce document signé avec ses pièces.

| | |
|---|---|
| Clinique | |
| Version du volet produit adoptée | 1.0 du 2026-11-27 |
| Version de cette annexe | |
| Date de début du projet | |
| Date prévue d'utilisation avec des données réelles | |

Temps estimé pour une petite clinique qui a déjà sa politique : quelques heures de décisions, réparties entre la
personne responsable, le médecin responsable et l'accueil. Les sections marquées ★ bloquent la mise en service.

---

## 1. Identification et responsabilités ★

| Question | Réponse |
|---|---|
| Nom légal de la clinique et de la société qui l'exploite (s'il y a lieu) | |
| Numéro d'entreprise du Québec (NEQ) | |
| Adresse(s) des lieux de soins | |
| La clinique est-elle un « cabinet privé de professionnel » (LRSSS Annexe II, par. 1)? Préciser la profession (médecin, autre) | ☐ Oui ☐ Non ☐ À vérifier |
| Personne ayant la plus haute autorité (art. 100) — nom, titre | |
| Personne responsable de la protection des renseignements : la plus haute autorité **ou** son délégué. Si délégation : nom, titre, date de la délégation **écrite** (art. 100 : d'abord à un administrateur ou gestionnaire, à défaut à un membre du personnel ou un professionnel qui y exerce) | |
| Titre et coordonnées de la personne responsable transmis au ministre et à la CAI, et publiés (art. 102) — date et moyen | |
| Suppléant en cas d'absence (incidents) | |
| Personne désignée pour l'application des normes et de la sécurité des produits technologiques (r.2 art. 16) | |
| Date prévue de la prochaine évaluation des produits au regard de ces normes (r.2 art. 17 : au moins aux 2 ans) | |
| Médecin responsable des contenus cliniques (questionnaires, seuils, retenues de documents) | |
| Responsable de l'accueil | |
| Personnes consultées pour cette EFVP (nom, rôle, date) | |
| Avocat ou conseiller consulté (facultatif) | |

Rappel sur les sanctions (LRSSS) : détenir des renseignements sans respecter les art. 99 à 111 (EFVP comprise) :
15 000 à 150 000 $ pour une personne morale (art. 160 par. 7); minimum et maximum **doublés** pour l'administrateur ou
le dirigeant de la société (art. 162); double pour une première récidive, **triple** ensuite (art. 161); chaque jour
compte (art. 163).

---

## 2. Ce que la clinique active ★

| Module | Activer? | Date | Finalité retenue (voir volet produit §1.2) | Conditions |
|---|---|---|---|---|
| Phase 0 — suivis, alertes, questionnaires préalables, rendez-vous, dossier, documents, messages | ☐ | | | |
| Envois par courriel | ☐ | | | |
| Envois par texto | ☐ | | | |
| Phase 1A — Arrivées et carte d'assurance maladie | ☐ | | | |
| Phase 1B — Préparer ma visite (`previsit_enabled`) | ☐ | | | Exige le texte d'avis (section 6) |
| Phase 2 — Mon dossier (`portal_enabled`) | ☐ | | | Exige les décisions de la section 5 (2) |
| Phase 2 — sections médicales (`portal_show_medical`) | ☐ | | | [CL] |
| Phase 2 — documents (`portal_show_documents`) | ☐ | | | [CL] |
| Phase 2 — arrivée autonome (`self_arrival_enabled`) | ☐ | | | |
| Phase 3 — Partage (`delegation_enabled`) | ☐ | | | Exige les décisions de la section 5 (3) |
| Phase 3 — délégation par un mineur de 14-17 ans (`delegation_minor_enabled`) | ☐ | | | |
| Phase 3 — notes visibles au patient (`portal_show_notes`) | ☐ | | | [CL] |

Le produit prend-il des décisions fondées exclusivement sur un traitement automatisé? Réponse proposée par le
fournisseur : **non** (les alertes informent un clinicien qui décide). La clinique confirme : ☐ Non ☐ Oui (expliquer)

---

## 3. Personnel, rôles et comptes ★

### 3.1 Utilisateurs

| Nom | Poste | Rôle Aftercare (ADMIN / PHYSICIAN / NURSE / RECEPTION) | Pourquoi ce rôle (moindre privilège) | Engagement de confidentialité signé (date) | Formation (date) |
|---|---|---|---|---|---|
| | | | | | |
| | | | | | |
| | | | | | |

Rappels : PHYSICIAN et NURSE ont exactement les mêmes droits et voient **tous** les patients (aucune restriction par
équipe aujourd'hui). RECEPTION voit la liste de tous les patients avec coordonnées et date de naissance. ADMIN a tous
les droits, dont le journal d'accès. Limiter le nombre d'ADMIN : nombre retenu : ____.

### 3.2 Règles de comptes (cocher ce qui est adopté)

- ☐ Aucun compte partagé, y compris à l'accueil (sinon le journal d'accès désigne la mauvaise personne).
- ☐ Authentification multifacteur exigée pour tous (réglage du locataire d'identité; à confirmer avec le fournisseur).
- ☐ Départ d'un employé : désactivation le jour même (effet immédiat dans le produit) — responsable : ______.
- ☐ Revue annuelle des catégories d'utilisateurs, de la journalisation, du registre des communications et de
  l'efficacité des mesures (r.2 art. 6) — responsable : ______, mois : ______.
- ☐ Analyse au moins annuelle des accès, utilisations et communications (r.2 art. 7) — responsable : ______,
  mois : ______. Porter attention aux révélations de NAM, aux recherches par NAM et aux doublons forcés.
- ☐ Formation reconnue par le ministre à l'embauche et rappel annuel (r.2 art. 1-2) — fournisseur de la formation : ______.

---

## 4. Hébergement, sous-traitants et contrat ★

| Question | Réponse |
|---|---|
| Lieu de l'hébergement principal (base, documents) | ☐ Québec (défaut sûr) ☐ Autre : ______ |
| Lieu des sauvegardes et de la reprise après sinistre | ☐ Québec ☐ Autre : ______ |
| Hébergeur (nom) et certifications fournies | |
| Relais courriel choisi (nom, lieu de traitement) | |
| Fournisseur de textos choisi (nom, lieu de traitement — Twilio : États-Unis selon la documentation du produit) | |
| Fournisseur d'identité du personnel (Auth0) : région du locataire | |
| Accès du fournisseur à la production : depuis où, par qui, journalisé? | |
| **Si un élément ci-dessus est hors Québec** : analyse art. 78 et 45 faite (sensibilité, finalité, mesures y compris contractuelles, régime juridique du lieu), conclusion « protection adéquate » oui/non, date, pièce jointe | |
| Contrat avec le fournisseur conforme à l'art. 77, signé (date) — clauses vérifiées : dispositions de la loi; mesures de protection; usage limité au contrat; engagements de confidentialité du personnel du fournisseur; produits autorisés seulement; avis « sans retard » de toute violation ou tentative; droit de vérification; restitution gratuite; non-conservation et destruction sécuritaire à la fin; sous-traitants déclarés et liés | ☐ Toutes les clauses présentes |
| Liste des sous-traitants reçue (date) | |
| Plan de sortie : format d'export complet et délai de destruction attestée en fin de contrat | |

Un changement de lieu ou de sous-traitant exige une mise à jour de cette annexe et, hors Québec, une nouvelle analyse
art. 78 avant le changement.

---

## 5. Décisions de nécessité et de politique ★

| # | Question | Décision de la clinique | Motif | Par / date |
|---|---|---|---|---|
| P9 | La clinique est un cabinet privé de professionnel (Annexe II) | | | |
| P1 | Conserver le NAM pour des soins **non assurés**? (A-29 art. 9.0.0.1 : la carte ne peut être exigée que pour des services assurés; art. 9.1 : la clinique ne garde pas la carte; LRSSS art. 13 : nécessité) | ☐ Non ☐ Oui, pour : ______ | | |
| P2 | Supprimer le masque du NAM (recommandé : oui, action A-01 du volet produit) | | | |
| Q1 | La réception peut chercher par NAM, poser un NAM absent et l'échéance, sans jamais le voir (phase 1A) | ☐ Oui ☐ Non | | |
| — | Sexe/genre et adresse : finalité? Les conserver? | | | |
| — | Courriel et téléphone facultatifs | ☐ Oui | | |
| A-17b | Libellé des messages : retirer « après votre intervention »? | ☐ Neutre ☐ Actuel | | |
| P4 | Patient de 14 à 17 ans : à quelle coordonnée envoyer le lien? Le dossier doit-il indiquer si la coordonnée est celle du patient ou d'un parent? | | | |
| — | Changement de coordonnées demandé par téléphone : comment vérifier l'identité de l'appelant? | | | |
| Q8 (2) | La réception peut inviter à Mon dossier et confirmer l'identité | ☐ Oui ☐ Non | | |
| §16.3 (2) | Méthodes d'identité acceptées pour le niveau VERIFIED (pièce avec photo; carte avec photo; connu de la clinique) — la carte sans photo n'en est pas une | | | |
| §16.3 (2) | Accès des 14-17 ans à un compte | | | |
| §16.3 (2) | Journal présenté au patient : quels événements, rôles affichés? | | | |
| §16.3 (2) | Durée maximale d'une retenue de document; qui peut en poser [CL] | | | |
| §22.2 (3) | Délégation par un 14-17 ans; procédure de l'avis art. 24; preuve de représentation conservée; tuteur et journal; octroi assisté suffisant comme preuve du consentement; décès; diffusion des notes [CL] | | | |
| Q9 | Arrivée autonome avec un code à 4 chiffres | ☐ Non ☐ Oui | | |

---

## 6. Avis de collecte, consentements et libellés ★

### 6.1 Avis de collecte (LRSSS art. 14)

L'art. 14 énumère ce dont la personne doit être informée lors de la collecte (six éléments, dont la durée de
conservation et le droit de restreindre l'accès). **Vérifiez la liste exacte dans le texte de l'art. 14** et
rédigez l'avis pour qu'il couvre chaque élément. Le produit affiche ce texte à l'étape « avis » de la phase 1B; tant
qu'il est vide, l'étape est masquée.

| Version | Texte français | Texte anglais | Validé par / date |
|---|---|---|---|
| | | | |

Points à couvrir pour ce produit en particulier : messages par courriel ou texto et ce qu'ils contiennent; le lien
personnel est confidentiel et ne doit pas être transféré; ne pas utiliser les messages en cas d'urgence (911, 811);
lieu de l'hébergement et sous-traitants hors Québec s'il y a lieu; possibilité de réponse par un aidant (1B).

### 6.2 Consentement aux communications

| Libellé lu ou montré au patient (FR) | Libellé (EN) | Comment la preuve est conservée (r.2 art. 3) | Validé par / date |
|---|---|---|---|
| | | Le produit enregistre l'état, la date et l'auteur | |

### 6.3 Libellés des messages

Les libellés du produit sont des espaces réservés. Joindre les libellés approuvés (FR et EN) pour chaque modèle
activé : lien de suivi, rappel quotidien, lien de rendez-vous, rappel de rendez-vous, (1B) second rappel,
(2) codes, invitations, avis de sécurité, (3) invitation au délégué, avis d'octroi et de fin.

Validé par : ______ Date : ______

### 6.4 Texte pour les cartes échues (1B)

Texte de la clinique (à valider avec votre agence de facturation) : ______

---

## 7. Durées de conservation ★

Le produit conserve tout **indéfiniment** tant que la clinique n'a pas fixé de durée et que l'exploitation n'a pas
activé la purge. Certaines catégories ne sont pas encore purgeables par le produit (marquées « non purgeable »;
action A-10 du volet produit). Les durées sont la décision de la clinique; tenir compte des obligations
professionnelles applicables à la tenue des dossiers (à vérifier par la clinique).

| Catégorie | Durée retenue (mois) | Fondement / justification | Purge par le produit |
|---|---|---|---|
| Suivis fermés ou échus, avec réponses et alertes | | | Oui |
| Documents supprimés logiquement | | | Oui |
| Messages | | | Oui |
| Notifications terminées | | | Oui |
| Journal d'accès (12 mois minimum dans le produit) | | | Oui |
| Dossier patient complet (identité, antécédents, notes, documents actifs) | | | **Non purgeable** (A-10) |
| Notes et antécédents supprimés logiquement | | | **Non purgeable** (A-10) |
| Rendez-vous et réponses préalables | | | **Non purgeable** (A-10) |
| Sauvegardes (rotation) | | | Exploitation |
| (1B) Préparations de visite, demandes de changement décidées | | | À construire |
| (2) Sessions, défis, invitations, lignes du journal du portail | | | À construire |
| (3) Délégations terminées, demandes d'accès fermées | | | À construire |
| Registre des incidents (au moins 5 ans, r.1 art. 16) | | | Hors produit |

Activation de la purge réelle demandée à l'exploitation le : ______ par : ______

Destruction : méthode irréversible et preuve (r.2 art. 12-14) : ______

---

## 8. Incidents de confidentialité ★

| Contact | Nom | Téléphone | Courriel |
|---|---|---|---|
| Personne responsable (art. 109 : consultée pour toute évaluation de risque) | | | |
| Suppléant | | | |
| Fournisseur — contact incident (avis « sans retard », art. 77) | | | |
| Conseiller juridique (facultatif) | | | |
| Assureur (cyberrisque), s'il y a lieu | | | |

| Question | Réponse |
|---|---|
| Où est tenu le registre des incidents (art. 110, contenu r.1 art. 15, conservé au moins 5 ans)? | |
| Comment le personnel signale un incident (qui, comment, en combien de temps)? | |
| Modalités pour aviser le ministre, la CAI et les personnes (art. 109; contenu r.1 art. 11-14) — vérifier les modalités publiées en vigueur | |
| Date du dernier exercice sur table (scénarios du volet produit §11) | |

---

## 9. Appareils et lieux de la clinique ★

| Mesure | Adoptée? | Précisions |
|---|---|---|
| Postes de travail : session Windows/macOS personnelle, verrouillage automatique ≤ 5 min | ☐ | |
| Chiffrement du disque des postes et portables | ☐ | |
| Système et navigateur à jour (mise à jour automatique) | ☐ | |
| Aucun navigateur partagé entre employés pour Aftercare; déconnexion en fin de quart | ☐ | |
| Écran de l'accueil non visible depuis la salle d'attente (orientation, filtre) | ☐ | |
| Noms des patients non lus à voix haute avec le motif de visite | ☐ | |
| Documents téléchargés : supprimés du dossier « Téléchargements » après usage; pas de clé USB | ☐ | |
| Imprimantes : bac surveillé, impression sécurisée si disponible | ☐ | |
| Téléphones et portables : code de verrouillage, effacement à distance | ☐ | |
| Wi-Fi des patients séparé du réseau du personnel | ☐ | |
| Lecteur de carte USB (1A) : en mode clavier, testé avec de vraies cartes; aucune mémoire de lecture conservée | ☐ | |
| Aucun accès à Aftercare depuis un appareil personnel non géré | ☐ | |
| Copie d'un lien patient dans le presse-papiers : coller seulement dans le message destiné au patient | ☐ | |

---

## 10. Procédures locales et plan d'action de la clinique

| Procédure | Responsable | Écrite (date) |
|---|---|---|
| Vérifier courriel et téléphone avec le patient à chaque visite (ou via la phase 1B) | | |
| Changement de coordonnées demandé à distance : identification de l'appelant | | |
| Patient de 14-17 ans : coordonnée propre au patient, soins confidentiels | | |
| Demandes d'accès et de rectification : réponse au plus tard dans 30 jours; le silence vaut refus (art. 34) | | |
| Demande de restriction d'un intervenant (art. 7) | | |
| (2) Confirmation d'identité au comptoir pour le niveau VERIFIED | | |
| (3) Octroi assisté au comptoir : seulement à la demande du patient, en privé | | |
| (3) Inscription d'un représentant légal (pièces vues, rien de copié) | | |

### 10.1 Actions du volet produit qui concernent la clinique

| Action (volet produit §10) | Responsable nommé à la clinique | Échéance | Fait (date) |
|---|---|---|---|
| A-13 Analyse art. 78 adoptée | | | |
| A-14 Contrat art. 77 signé | | | |
| A-26 Règle pour les 14-17 ans | | | |
| A-24 Revue annuelle planifiée | | | |
| A-32 Règles particulières (art. 97) applicables repérées | | | |

---

## 11. Acceptation des risques résiduels ★

Seuil de tolérance de la clinique : ☐ celui du volet produit (aucun résiduel > « modéré », 4) ☐ plus strict : ______

Pour chaque risque dont le niveau **cible** dépasse le seuil, ou dont l'action n'est pas faite à la date de mise en
service, la clinique décide :

| ID | Niveau à la mise en service | Décision (accepter / refuser / reporter la fonction) | Motif | Propriétaire du risque à la clinique | Date de réévaluation |
|---|---|---|---|---|---|
| R-48 (test d'intrusion) | | | | | |
| R-80 (prise de compte par texto, phase 2) | | | | | |
| R-82 (fichier exporté, phase 2) | | | | | |
| R-90 (contrainte familiale, phase 3) | | | | | |
| R-43 (litige familial, coordonnées) | | | | | |
| | | | | | |

Une non-conformité (R-13, R-14, R-46, R-49 du volet produit) **ne peut pas être acceptée** : la fonction ou le
traitement visé ne démarre pas tant qu'elle n'est pas éliminée.

---

## 12. Registre public des produits technologiques (art. 107)

Entrée proposée (contenu prévu par r.1 art. 10 — vérifier le texte en vigueur) :

| Élément | Texte proposé |
|---|---|
| Type de produit | Logiciel infonuagique de suivi postopératoire, de rendez-vous et d'accueil |
| Description et finalité | Suivi du rétablissement après une intervention, questionnaires préalables, gestion des rendez-vous et des arrivées, messages avec les patients |
| Fournisseur | (nom légal du fournisseur) |
| Produit certifié | Non |
| Décision fondée exclusivement sur un traitement automatisé | Non (à confirmer, section 2) |

Publié le : ______ à l'adresse : ______

---

## 13. Approbation ★

Je confirme que la clinique a lu le volet produit version 1.0, complété la présente annexe, pris les décisions qui y
sont inscrites et accepté les risques résiduels listés à la section 11, pour les phases suivantes :
☐ 0 ☐ 1A ☐ 1B ☐ 2 ☐ 3

| Rôle | Nom | Titre | Signature | Date |
|---|---|---|---|---|
| Personne ayant la plus haute autorité (ou délégué désigné par écrit) | | | | |
| Personne responsable de la protection des renseignements (si différente) | | | | |
| Médecin responsable (contenus cliniques) | | | | |

Prochaine révision prévue : ______ (au plus tard à la prochaine version du produit ayant un effet sur la vie privée,
et après tout incident).

Pièces jointes : ☐ contrat art. 77 ☐ liste des sous-traitants ☐ analyse(s) art. 78 ☐ politique de gouvernance
(art. 105) ☐ délégation écrite (art. 100) ☐ texte d'avis ☐ libellés de messages ☐ attestation de formation
☐ rapport de test d'intrusion (résumé) ☐ réponse du Bureau de certification (fournisseur)
