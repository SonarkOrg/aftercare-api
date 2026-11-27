# Évaluation des facteurs relatifs à la vie privée (EFVP) — produit Aftercare

**Trousse EFVP du fournisseur, volet « produit »**, à adopter, compléter et signer par chaque clinique
(voir `efvp-annexe-clinique.md`).

| | |
|---|---|
| Version du document | 1.1 — 2026-11-27 (révisée après une revue de type inspection CAI et un test d'équipe rouge sur le code; voir §12.4 et annexe E) |
| Version du produit visée | branche `claude/determined-cray-fucw4d` à la date ci-dessus (code lu le 2026-11-26 et 2026-11-27) |
| Statut | **Projet** — aucune clinique n'utilise le produit; aucune donnée réelle n'est traitée |
| Rédaction | fournisseur (équipe produit), à titre de matériel d'appui; **ce n'est pas un avis juridique** |
| Approbation | aucune tant que la clinique n'a pas complété l'annexe et signé (section 13) |
| Prochaine révision | à chaque changement visé à la section 12, et au moins à chaque version majeure |

> **Ce document ne remplace pas l'EFVP de la clinique.** En droit, c'est l'organisme (la clinique, « cabinet privé de
> professionnel » de l'Annexe II de la LRSSS) qui « doit procéder » à l'EFVP (LRSSS art. 106 al. 1). Le seul
> substitut prévu par la loi est une EFVP « réalisée dans le cadre du processus menant à [la] certification » du
> produit (art. 106 al. 4); le produit **n'est pas certifié**. Le présent volet est donc un intrant : la clinique
> l'adopte, le complète par son annexe, accepte ou refuse les risques résiduels et le signe.

---

## Table des matières

0. Résumé
1. Projet et objet de l'EFVP
2. Rôles, responsabilités et consultations
3. Renseignements personnels concernés (inventaire, flux, accès, profondeur)
4. Nécessité et proportionnalité, par élément
5. Conformité : cadre légal, fondement, avis, droits des personnes
6. Conservation et destruction
7. Hébergement, communications hors Québec et sous-traitants
8. Mesures de sécurité réellement en place (et absentes)
9. Risques : méthode et registre
10. Plan d'action
11. Incidents de confidentialité
12. Contrôle des changements
13. Approbation et signatures
- Annexe A — Preuves techniques (chemins de fichiers)
- Annexe B — Sources juridiques et niveau de vérification
- Annexe C — Hors portée
- Annexe D — Mineurs et représentants (synthèse)
- Annexe E — Critiques rejetées ou acceptées en partie

Légende des étiquettes utilisées partout :

| Étiquette | Sens |
|---|---|
| **[C]** | Constaté dans le code source (chemin en annexe A) |
| **[V]** | Texte de loi ou de règlement ouvert et lu (version et date en annexe B) |
| **[I]** | Interprétation raisonnable, non tranchée par un texte ou une décision |
| **[S]** | Extrait de recherche seulement (page non ouverte) |
| **[PO]** | Décision qui appartient à la personne responsable de la protection des renseignements de la clinique |
| **[CL]** | Décision clinique (médecin ou infirmière responsable) |
| **[F]** | Décision ou engagement du fournisseur |

---

## 0. Résumé

### 0.1 En une phrase

Aftercare est un logiciel infonuagique de suivi postopératoire et d'accueil pour cliniques privées québécoises : le
personnel gère patients, rendez-vous, suivis quotidiens, alertes, documents et messages; le patient, sans compte,
répond à des questionnaires et écrit à la clinique par un lien personnel `/q/{code}`; les phases prévues ajoutent
l'accueil au comptoir avec saisie de la carte d'assurance maladie (1A), la préparation de la visite par le patient
(1B), un espace « Mon dossier » avec compte (2) et le partage avec des proches et représentants (3).

### 0.2 Déclencheurs légaux

| Déclencheur | Texte | Statut |
|---|---|---|
| Projet d'acquisition d'un produit technologique qui recueille, conserve, utilise, communique ou détruit des renseignements | LRSSS art. 106 al. 1 [V] (« de tout projet d'acquisition ») | **Applicable à chaque clinique**, au stade du projet, donc avant la décision d'acquérir [I] |
| Développement ou « refonte » (nouvelles phases 1A à 3) | art. 106 al. 1 [V] | Applicable à chaque phase qui constitue une refonte [I]; mise à jour par delta (section 12) |
| Mandat ou contrat impliquant une communication ou une conservation hors Québec | art. 78 et 45 [V] (art. 73 lu : il vise les communications « en vertu de l'article 72 », c.-à-d. prévues expressément par une loi; il ne s'applique pas aux mandats et contrats de service, régis par l'art. 78) | **Applicable** si l'hébergeur, le relais SMTP ou Twilio traite ou conserve hors Québec. Le lieu de traitement de chaque sous-traitant est une **déclaration à obtenir** de lui (contrat, entente de traitement, liste de ses sous-traitants) : la mention « Twilio : États-Unis » du README du produit n'est pas une preuve. Auth0 ne reçoit que des renseignements du personnel recueillis à des fins de gestion des ressources humaines, exclus de la LRSSS (art. 2 al. 3) : P-39.1 art. 17 pour la clinique employeur [I] (§7.5) |
| Contrat avec un prestataire qui n'est pas un organisme | art. 77 [V] | **Applicable** au contrat clinique–fournisseur; clauses obligatoires « sous peine de nullité » |
| Certification du produit | art. 92-96, 263 et Règle particulière 2013 [V] | Probablement non requise [I]; **à confirmer par écrit** auprès du Bureau de certification (section 7.6) |

### 0.3 Constat d'ensemble

Le produit a des bases utiles, mais plusieurs sont plus faibles qu'elles n'en ont l'air; chaque réserve ci-dessous a
été vérifiée dans le code [C] :

- politique d'accès « refus par défaut » testée ligne à ligne; rôles relus dans l'annuaire du personnel à chaque
  requête, jamais tirés du jeton;
- caviardage côté serveur pour la réception — **contourné** tant que la réception reçoit les liens patients en clair,
  qui ouvrent tout le fil de messages (R-27, A-44);
- chiffrement AES-256-GCM du NAM — **sans effet tant que A-01 n'est pas fait** (masque reconstructible, R-01) — et
  des codes de lien;
- réponse 404 uniforme sur les liens; consentement vérifié à l'envoi (mais la même personne peut le rétablir juste
  après avoir changé la coordonnée, R-43);
- file d'envoi sans corps de message; journaux applicatifs **écrits par notre code** sans renseignement de santé
  (constaté par lecture le 2026-11-27, non garanti par un test; les exceptions non gérées sont journalisées par le
  conteneur avec leur message, A-48);
- polices auto-hébergées, aucun script tiers (constaté le 2026-11-27, non garanti par un test).

**Il n'est pas prêt pour des données réelles.** Deux listes distinctes bloquent la mise en production.

**A. Non-conformités et éléments non acceptables** — ils ne se notent pas et ne s'acceptent pas : ils doivent être
éliminés avant la mise en production (méthode §9.1).

| ID | Non-conformité ou élément non acceptable | Texte | Action | Échéance |
|---|---|---|---|---|
| R-11 | Conservation illimitée par défaut; aucun moyen de détruire un dossier complet ni les éléments supprimés logiquement | art. 16 et 111; infraction art. 159 par. 1 [V] | A-10 | Prod |
| R-13 | Communication ou conservation hors Québec (hébergeur, relais SMTP, Twilio selon leur lieu réel) sans évaluation art. 78/45 ni entente art. 77 qui en tient compte | art. 78, 77 [V] | A-08, A-13, A-14, A-50 | Prod |
| R-14 | Aucun contrat art. 77 clinique–fournisseur | art. 77 (« sous peine de nullité »); art. 159 par. 5 et 160 par. 5 [V] | A-14 | Prod |
| R-46 | Aucun export structuré des renseignements recueillis auprès de la personne | art. 106 al. 2 [V] | A-11 | Prod |
| R-49 | Clinique : formation, engagements de confidentialité, revues annuelles | r.2 art. 1-2, 6-7 [V] | Annexe clinique | Prod |
| R-51 | Registre des communications de l'art. 265 ni tenu ni soutenu par le produit — c'est l'instrument du droit de l'art. 18 tant que l'art. 103 n'est pas en vigueur | art. 265, 18 [V] | A-25 | Prod |
| R-52 | Collecte non nécessaire imposée : genre en texte libre, adresse, courriel et téléphone obligatoires dans le formulaire | art. 13; infraction art. 160 par. 2 [V] | A-17 | Prod |
| R-53 | Impossibilité d'appliquer une restriction d'accès demandée par la personne (tout clinicien voit tout patient) | art. 7; r.1 art. 3; r.2 art. 4 et 11 [V] | A-07 | Prod |
| R-54 | Collecte par lien (réponses, messages) sans aucun avis de l'art. 14 dans le produit en phase 0 | art. 14; art. 160 par. 2 [V] | A-54 (et avis papier, annexe §6) | Prod |
| R-25 | Questionnaires et seuils d'alerte « espace réservé » actifs sur de vrais patients (non conforme à la règle du produit, risque pour la sécurité) | — (sécurité) | A-53 | Prod |
| R-72 | (1B) Étape d'avis activée sans texte validé | art. 14 [V] | A-41 | 1B |

**B. Constats techniques bloquants** (risques notés « très élevés », détail §9) :

1. **Le NAM est reconstructible sans la clé** : la colonne en clair `health_number_masked` (4 lettres + 2 derniers
   chiffres) côtoie la date de naissance et le sexe en clair; les 6 chiffres cachés sont la date de naissance (+50 au
   mois pour le sexe féminin) [C]. Tout utilisateur `CLINICAL_READ` reçoit ce masque par `/medical`, sans la
   révélation journalisée (R-01).
2. **Aucune définition d'hébergement, de chiffrement au repos, de sauvegarde, de TLS vers la base ni de gestion de
   clé** [C]; toutes les autres données de santé sont en clair dans PostgreSQL [C]; l'application se connecte par
   défaut avec le superutilisateur `postgres` (R-02, A-52).
3. **La plupart des lectures ne sont pas journalisées** (liste complète des patients, fiche patient lue par un
   clinicien, pages du fil de messages demandées avec un curseur, rendez-vous et réponses préalables, suivis, alertes,
   documents listés, lectures par lien, refus `NOT_STAFF`) [C]; le journal est « ajout seul » au niveau applicatif
   seulement (R-05, R-45).
4. **Le lien patient est un secret au porteur dans une URL**, valide jusqu'à 31 jours pour un suivi, sans second
   facteur, qui ouvre tout le fil de messages, et **remis en clair à la réception** avec un bouton Copier (R-03, R-27).
5. **La réception peut rediriger les liens d'un patient** : changer le courriel, rétablir aussitôt le consentement,
   puis envoyer le lien (R-43).
6. **La session du personnel ne se termine pas vraiment** : la session Auth0 permet d'obtenir un nouveau jeton sans
   identifiants après un rechargement; MFA non imposée par le produit (R-07, R-08).
7. **Exploitation fragile** : cadriciel Spring Boot 3.2.3 hors support (R-48), STARTTLS non exigé vers le relais SMTP
   (R-16), fournisseurs d'envoi `log` par défaut qui marquent « envoyé » sans rien envoyer (R-28), fournisseur
   unipersonnel sans séparation des tâches (R-15, R-44).

### 0.4 Les 10 risques notés principaux (détail section 9)

Risques **notés** seulement; les non-conformités sont au tableau A de la section 0.3. Les niveaux sont **proposés
par le fournisseur**; la clinique les évalue (annexe §11).

| Rang | ID | Risque (pour les personnes) | Niveau actuel | Cible après action |
|---|---|---|---|---|
| 1 | R-07 | Compte du personnel pris (hameçonnage) sans MFA imposée; session Auth0 qui survit à la fermeture de l'onglet → tout le registre | Très élevé (12) | Modéré (4) |
| 2 | R-02 | Vol de la base ou d'une sauvegarde : notes, documents, réponses, messages en clair; compte de base superutilisateur | Très élevé (12) | Modéré (4) |
| 3 | R-43 | Redirection des liens et du fil d'un patient par un changement de coordonnée suivi d'un rétablissement du consentement | Très élevé (12) | Élevé (6) |
| 4 | R-01 | Reconstruction du NAM à partir du masque, de la date de naissance et du sexe (sans trace, par `/medical`) | Très élevé (12) | Très faible (2) |
| 5 | R-41 | Adolescent de 14-17 ans : le lien ou les messages arrivent au téléphone d'un parent; consentement d'un parent sans effet | Très élevé (12) | Élevé (8), acceptation écrite requise |
| 6 | R-24 | Erreur de dossier (homonyme, doublon) : soins sur les données d'un autre patient | Très élevé (12) | Élevé (8) jusqu'à mesure en clinique pilote |
| 7 | R-15 | Défaillance du fournisseur unipersonnel (départ, faillite, panne, perte de clé) : suivi interrompu, données non restituées | Très élevé (12) | Modéré (4) |
| 8 | R-48 | Vulnérabilité connue ou inconnue (cadriciel hors support, aucun test d'intrusion) | Très élevé (12) | Élevé (6) |
| 9 | R-27 | Personnel (réception comprise) qui ouvre un lien qu'il a émis : lecture du fil clinique sans trace, réponses falsifiées | Très élevé (9) | Très faible (2) |
| 10 | R-05 | Consultation par curiosité (tout clinicien voit tout patient; lectures non journalisées) | Très élevé (9) | Modéré (4) |

Autres risques « très élevés » (9) : R-03 lien transféré ou intercepté, R-04 mauvais destinataire, R-47 incident
non détecté, R-56 contenu des envois conservé chez le sous-traitant, R-58 copies locales.

### 0.5 Liste de vérification (modèle CAI, par analogie)

| Question | Réponse | Où |
|---|---|---|
| Le projet et l'objet de l'EFVP sont définis | Proposé par le fournisseur (par phase) — à confirmer par la clinique | §1 |
| L'inventaire et les flux sont faits (journaux et données inférées compris) | Proposé par le fournisseur — à confirmer par la clinique | §3 |
| La profondeur est proportionnée aux 5 facteurs de l'art. 106 al. 3 | Proposé par le fournisseur (profondeur complète) — à confirmer par la clinique | §3.5 |
| Les rôles sont établis | Oui, pour le fournisseur; **la clinique complète** | §2, annexe clinique |
| Les obligations et principes sont respectés | **Non, pas encore** (constats §0.3) | §5-8 |
| Les risques sont identifiés (cause, probabilité, conséquence pour les personnes) | Proposé par le fournisseur — la clinique évalue les notes | §9 |
| Des stratégies d'atténuation sont retenues | Proposées par le fournisseur — à retenir par la clinique | §10 |
| Des mécanismes de suivi existent | Proposés par le fournisseur (§12) — à confirmer par la clinique, qui nomme les responsables | §12, annexe clinique |

### 0.6 Décision demandée

- **Phase 0 (l'existant)** : ne pas mettre en production avec des données réelles avant que les non-conformités du
  tableau A (§0.3) soient éliminées et que les actions marquées « Prod » de la section 10 soient faites et vérifiées.
- **Phase 1A** : conditions **proposées par le fournisseur** (la clinique fixe les siennes, annexe §13) : phase 0
  approuvée, décisions Q1 et P1 (section 4.3) consignées; tant que Q1 n'est pas consignée, la permission
  `HEALTH_CARD_CAPTURE` n'est attribuée à personne et, tant que P1 n'est pas consignée, le NAM n'est pas recueilli.
- **Phases 1B, 2, 3** : chacune derrière un interrupteur désactivé par défaut; chacune exige une mise à jour de la
  présente EFVP (delta) et la signature de la clinique avant activation.

---

## 1. Projet et objet de l'EFVP

### 1.1 Contexte

Petites et moyennes cliniques privées du Québec (chirurgie d'un jour d'abord). Le fournisseur est une petite
entreprise montréalaise qui n'a encore aucun client. La douleur visée : le travail des secrétaires et infirmières
(appels de suivi, confirmations, recherche de dossiers, saisie en double) [voir `docs/research/front-desk-pain-points.md`].

### 1.2 Objectifs (finalités)

| # | Finalité | Phase |
|---|---|---|
| F1 | Tenir le dossier administratif et clinique utile au suivi (identité, coordonnées, antécédents pertinents, notes, documents) | 0 |
| F2 | Suivre le rétablissement après une intervention par des réponses quotidiennes et des alertes aux cliniciens | 0 |
| F3 | Préparer un rendez-vous (questionnaire préalable, état de préparation) | 0 |
| F4 | Communiquer avec le patient (lien personnel, messages, rappels) | 0 |
| F5 | Gérer les rendez-vous et l'arrivée au comptoir, retrouver le bon dossier, éviter les doublons | 0, 1A |
| F6 | Permettre au patient de préparer sa visite à distance (présence, coordonnées, carte, avis, consentement) | 1B |
| F7 | Permettre au patient d'exercer ses droits : voir, télécharger, savoir qui a consulté (art. 18), demander une correction | 2, 3 |
| F8 | Permettre au patient de partager l'accès avec un proche, et au personnel d'inscrire un représentant légal | 3 |
| F9 | Assurer la sécurité, la reddition de comptes et la conservation (journal d'accès, rétention, rapports agrégés) | 0 |

Aucune finalité secondaire : pas de publicité, pas de revente, pas d'entraînement de modèles, pas de recherche. Le
fournisseur s'engage à ne pas utiliser les renseignements des cliniques pour développer ou tester le produit, ni à
les verser dans un outil tiers, y compris un assistant de programmation par IA [F]. Cet engagement n'a de force que
s'il est inscrit au contrat art. 77 (A-14); le critère TGV P11.19 sert de cible de conception.

### 1.3 Portée par phase (chaque phase est approuvable seule)

| Phase | Contenu | Migration | État | Interrupteur |
|---|---|---|---|---|
| **0 — Existant** | Suivis et réponses quotidiennes (FHIR R4 sous-ensemble), alertes, questionnaire préalable et état de préparation, rendez-vous et indicateurs, dossier patient (renseignements médicaux, NAM chiffré, contacts d'urgence, équipe soignante, notes, documents, messages, journal d'accès), paramètres, rapports, rôles, file d'envoi courriel/texto, tâche de suivi manqué, tâche de rétention, limitation de débit publique | V1-V6 | Construit [C] | — |
| **1A — Accueil** | Écran « Arrivées », saisie ou lecture (lecteur USB en mode clavier) du NAM, recherche par index aveugle, création rapide (prénom, nom, date de naissance), sans rendez-vous, annulation de l'arrivée, journalisation des lectures de rendez-vous | V7 | Spécifié, non construit | Aucun (pas de nouvelle surface publique) |
| **1B — Préparer ma visite** | Étape d'identité par date de naissance sur la page du lien, confirmation de présence, proposition de changement de coordonnées, échéance de carte, avis et consentement, second rappel | V8 | Spécifié | `previsit_enabled`, désactivé |
| **2 — Mon dossier** | Comptes patients (code à usage unique, clé d'accès optionnelle), niveaux BASIC/VERIFIED, lecture du dossier, journal des accès, téléchargement PDF + FHIR, retenue de documents, arrivée autonome optionnelle | V9 | Spécifié | `portal_enabled` et sous-interrupteurs, désactivés |
| **3 — Partage** | Personne de confiance, octroi assisté au comptoir, représentants légaux, transitions (14 ans, décès), demandes d'accès et de rectification, visibilité des notes | V10 | Spécifié | `delegation_enabled`, désactivé |

Source des phases 1A à 3 : `docs/specs/checkin-and-patient-access-spec.md` (sections 1 à 30). Les risques des phases
1A à 3 sont évalués sur la conception; ils doivent être revus sur le code livré (section 12).

**Correspondance avec la spécification r3 (2026-11-27).** La spécification a été redécoupée après la version 1.0 de
ce document. Le présent document garde ses libellés : **EFVP 1A** (accueil et carte) = spéc. **1A « Arrive by name »**
(V7 : arrivées, consentement en un clic `PUT …/contact-consent`, journal des lectures de rendez-vous) **+ 1B « Card and
new patient »** (V8 : carte, recherche par NAM, création rapide, masque raccourci); **EFVP 1B** (préparer ma visite) =
spéc. **1C** (V9); **EFVP 2** = spéc. 2 (V10); **EFVP 3** = spéc. 3 (V11). Deux points de la spécification r3 touchent
cette EFVP : (1) le nouveau `PUT /api/patients/{id}/contact-consent` (`PATIENT_WRITE`) rend le rétablissement du
consentement après un changement de coordonnée encore plus rapide (R-43 : A-45 doit le couvrir); (2) le masque
raccourci `•••• •••• ••12` **ne supprime pas R-01** (voir §4.2 et A-01). Une renumérotation complète est prévue à la
version 1.2.

### 1.4 Ce que l'EFVP ne couvre pas

Voir l'annexe C. En bref : la facturation RAMQ, le DSQ et toute intégration gouvernementale (inexistants), la question
de l'instrument médical (Santé Canada), le contenu clinique des questionnaires (espace réservé jusqu'à validation
[CL]), les renseignements personnels non liés à la santé que le fournisseur détient pour lui-même (régis par
P-39.1, politique distincte du fournisseur).

### 1.5 Modèle de déploiement [F]

Le code n'a **aucun modèle de locataire** : aucune colonne `clinic_id`, un seul jeu de paramètres de clinique, un seul
schéma [C]. Le fournisseur retient donc le modèle suivant, qui est une condition de la présente EFVP :

| Élément | Modèle retenu |
|---|---|
| Instance de l'application | Une par clinique |
| Base de données et documents | Une base par clinique, jamais partagée |
| Clé `PHI_ENCRYPTION_KEY` | Une clé par clinique, dans un gestionnaire de secrets; garde partagée avec la clinique (A-09, A-28) |
| Sauvegardes | Propres à chaque clinique, même région que la base |
| Locataire Auth0 ou application Auth0 | Distinct par clinique, ou organisation distincte, de sorte qu'un compte d'une clinique n'ouvre jamais une autre instance |
| Export et destruction en fin de contrat (A-12) | Portent sur l'instance, la base, la clé et les sauvegardes de la clinique |

Ce modèle écarte le risque de fuite entre cliniques. **Tout passage à une base ou une instance partagée** est un
changement visé au §12.2 (point 12) : il exige une mise à jour de cette EFVP, l'ajout du risque « R-55 fuite
inter-cliniques » (proposé à 2×4 = 8) et des tests d'isolement avant toute mise en service. Action A-50.

---

## 2. Rôles, responsabilités et consultations

| Partie | Rôle juridique | Responsabilités dans cette EFVP |
|---|---|---|
| La clinique (organisme de l'Annexe II LRSSS) | Détentrice des renseignements; responsable de leur protection (art. 99) | Réalise et signe son EFVP; fixe les finalités, les durées de conservation, les avis et consentements; accepte ou refuse les risques résiduels; tient ses registres |
| Personne ayant la plus haute autorité de la clinique | Responsable de la protection des renseignements par défaut (art. 100) [V] | Peut déléguer par écrit à un administrateur ou un gestionnaire, à défaut à un membre du personnel ou un professionnel qui y exerce; le délégué agit de façon autonome [V] |
| Fournisseur (Aftercare) | Prestataire de services de la clinique (art. 77), **pas un organisme** | Fournit ce volet, la preuve technique, le contrat art. 77, la liste des sous-traitants; avise la clinique « sans retard » de toute violation (art. 77) ; ne peut pas assumer les obligations de la clinique (l'entente de l'art. 101 ne vaut qu'entre organismes [V]) |
| Sous-traitants du fournisseur (hébergeur, relais SMTP, Twilio; Auth0 pour le personnel) | Tiers auxquels le fournisseur s'adjoint (art. 77 dernier al.) | Le fournisseur en donne avis à la clinique; ils sont soumis aux mêmes obligations; leurs engagements de confidentialité et leurs avis de violation passent par le fournisseur |
| Personne désignée pour les normes technologiques | r.2 art. 16 [V] | Désignée par la clinique; évalue au moins aux 2 ans les produits technologiques au regard des normes (r.2 art. 17) — ce n'est **pas** une révision d'EFVP |

Consultations à mener par la clinique (à consigner dans l'annexe) : personne responsable — la loi n'impose pas sa
consultation au début du projet [V] (contrairement à P-39.1 art. 3.3); la clinique la consulte dès le début
(recommandation) et la consulte obligatoirement pour l'évaluation de tout incident (art. 109) —, médecin responsable [CL],
personnel de l'accueil (charge de travail), conseiller juridique au besoin. Le fournisseur a consulté : le code, la
spécification, et les textes de l'annexe B. **Aucun patient ni aucune clinique n'a été consulté** (aucun client) —
limite reconnue. Le fournisseur est une société **sans employé** : une seule personne développe, exploite et
détient les accès; il n'y a pas de séparation des tâches (R-15, R-44).

---

## 3. Renseignements personnels concernés

### 3.1 Inventaire — phase 0 (existant)

Seules deux colonnes sont chiffrées au niveau du champ (AES-256-GCM, IV aléatoire de 12 octets, étiquette de 128 bits,
préfixe `v1:`) : `patients.health_number_enc` (AAD `patient:{id}`) et `patient_access_links.code_enc` (AAD
`access-link:{patientId}`) [C]. **Tout le reste est en clair dans PostgreSQL** [C].

| # | Données (table.colonnes) | Contenu | Sensibilité | Chiffré au champ | Lecture | Écriture | Origine |
|---|---|---|---|---|---|---|---|
| D1 | `patients.first_name, last_name, email, phone, gender, city, state, zip` | Identité, coordonnées | Élevée | Non | Les 4 rôles (la liste renvoie courriel, téléphone, genre et adresse de **tous** les patients) | Les 4 rôles; suppression ADMIN | Personnel |
| D2 | `patients.date_of_birth` | Date de naissance | Élevée | Non | Les 4 rôles, dans la fiche du patient (absente des lignes de la liste) | Les 4 rôles | Personnel |
| D3 | `patients.health_number_enc` | NAM | Très élevée | Oui | Révélation : cliniciens + ADMIN, motif obligatoire, journalisée | Cliniciens + ADMIN (`CLINICAL_WRITE`) | Personnel |
| D4 | `patients.health_number_masked` | `TREM •••• ••12` | **Très élevée en pratique** (reconstruction, R-01) | Non | Cliniciens + ADMIN (`/medical`) | Avec le NAM | Dérivé |
| D5 | `patients.preferred_channel, preferred_language, contact_consent (+ date, auteur)` | État du consentement aux communications | Moyenne | Non | Les 4 rôles | Les 4 rôles | Personnel |
| D6 | `patient_allergies, patient_medications, patient_procedures` (dont `surgeon_name`, `surgeon_id`, `performed_on`), `patient_diagnoses` (dont `icd10code`) | Clinique; nom du chirurgien et date de l'intervention | Très élevée | Non | `CLINICAL_READ` | `CLINICAL_WRITE`; suppression logique (la ligne reste) | Personnel |
| D7 | `care_notes.body` (5000), `delete_reason` | Notes cliniques | Très élevée | Non | `CLINICAL_READ` | `CLINICAL_WRITE`; correction par l'auteur 15 min; suppression logique (le texte reste) | Personnel |
| D8 | `patient_documents` (dont `title` et `original_filename` en texte libre — souvent le nom du patient et le diagnostic —, `sha256`) + `document_blobs.bytes` | Congés, résultats, imagerie, consentements (PDF/JPEG/PNG ≤ 10 Mo); titres repris dans D15 | Très élevée | Non | `CLINICAL_READ` | `CLINICAL_WRITE`; suppression logique (les octets restent) | Personnel |
| D9 | `check_ins.response_json`, `check_in_date` | Réponses quotidiennes (symptômes) | Très élevée | Non | `CLINICAL_READ` | Patient par lien | Patient |
| D10 | `appointment_intakes.response_json`, `appointment_intake_flags` | Réponses préalables et signaux | Très élevée | Non | `CLINICAL_READ`; la réception ne voit que l'existence et le nombre de signaux | Patient par lien | Patient |
| D11 | `alerts` (dont `answer_value`, `resolution_note` en texte libre de 1000 caractères, `acknowledged_by`) | Alertes cliniques (valeur, message, gravité, résolution) | Très élevée (inférée) | Non | `CLINICAL_READ` | `CLINICAL_WRITE`, tâches | **Inféré** par règles |
| D12 | `follow_ups` | Spécialité, date de congé, fin, statut : révèle le type de chirurgie | Élevée | Non | `CLINICAL_READ`; retiré de la liste pour la réception | `CLINICAL_WRITE` | Personnel |
| D13 | `appointments` (dont `clinician`, `location` en texte libre, `reviewed_by`) | Type, spécialité, date, clinicien, lieu, statut | Élevée | Non | Les 4 rôles; spécialité retirée pour la réception | Les 4 rôles; révision `CLINICAL_WRITE` | Personnel |
| D14 | `patient_messages.body` (2000), `read_by_patient_at`, `read_by_staff_at`, `access_link_id`, `staff_name` | Messages libres patient–clinique; les accusés montrent quand le patient a lu; quiconque détient le lien peut marquer les messages lus | Très élevée | Non | `CLINICAL_READ`, **et en pratique quiconque peut émettre un lien, réception comprise** (R-27); le porteur de tout lien utilisable | `CLINICAL_WRITE`; patient par lien (ou toute personne qui détient le lien) | Les deux |
| D15 | `patient_activity.summary, summary_fr` (300) | Chronologie : aperçu des messages (140 premiers caractères), titres de documents, texte d'alerte | Très élevée (copie) | Non | `CLINICAL_READ` | Système | Dérivé |
| D16 | `emergency_contacts` | Nom, lien, téléphone, langue d'un tiers | Élevée (tiers) | Non | Les 4 rôles | Les 4 rôles | Personnel |
| D17 | `care_team_assignments` | Lien personnel–patient | Moyenne | Non | Les 4 rôles | `CLINICAL_WRITE` | Personnel |
| D18 | `patient_access_links.code_hash` (SHA-256), `code_enc`, `created_by`, `revoked_at` | Identifiant du patient (secret) | Très élevée | `code_enc` oui (réversible avec la clé, alors que le commentaire de `AccessLinkService` dit « never stored »); hachage d'une valeur aléatoire de 256 bits | Le code clair est **remis en clair à tout rôle `APPOINTMENT_WRITE` (réception comprise)** à la création du rendez-vous et à la régénération, et affiché avec un bouton Copier | `CLINICAL_WRITE` (suivi), `APPOINTMENT_WRITE` (rendez-vous, inclut la réception) | Système |
| D19 | `notification_outbox` | Patient, modèle, canal, destinataire **masqué**, identifiant du fournisseur; **ni corps ni lien** | Moyenne (le modèle révèle suivi ou rendez-vous) | Non | `PATIENT_READ`; réception : modèles de rendez-vous seulement | Système, personnel | Système |
| D20 | `audit_events` | Sujet, nom, action, patient, ressource, détail court | Élevée. Le nom d'un membre du personnel **accolé à un patient** est un renseignement de santé (art. 2 al. 1 par. 3° : « l'identité des personnes … qui les ont offerts ») [V]; motifs libres | Non | ADMIN seulement | Système | Système |
| D21 | `staff_members`; colonnes `*_by_sub` / `*_by_name` réparties dans de nombreuses tables (≈ 40 occurrences dans `V1`, plus `V4`-`V5`) | Nom affiché, courriel, sujet Auth0, rôle, langue; auteur de chaque acte | Moyenne (employés); renseignement de santé quand accolé à un patient (art. 2 al. 1 par. 3°) | Non | `STAFF_READ` (tous); sujets avec `STAFF_MANAGE` | ADMIN | Personnel |
| D22 | `clinic_settings, retention_runs, job_locks, questionnaire_definitions` | Configuration, compteurs, contenu des formulaires | Faible | Non | Lecture des paramètres : tous; avis/rétention : ADMIN | ADMIN | Système |

Données **automatiquement générées ou inférées** (à inclure selon la recommandation de la CAI, par analogie) :
alertes et gravité (D11), état de préparation et signaux (D10), aperçus de chronologie (D15), indicateurs et rapports
agrégés (`ReportService`, accès `REPORTS_READ`), métadonnées d'envoi (D19), journal d'accès (D20), journaux
applicatifs (identifiants et compteurs pour ce que notre code écrit [C]; les exceptions non gérées sont écrites par
le conteneur avec message et pile, A-48), adresses IP traitées **en mémoire seulement** pour la limitation de débit
(clé par IP, IPv6 ramené au /64, non persistée [C]), compartiments de débit par code (hachages de code en mémoire),
table de limitation des refus d'accès (sujets du personnel et chemins, en mémoire, `StaffAccessDeniedHandler`), langue
du patient dans le `localStorage` **de l'appareil du patient** (page du lien), témoin de session Auth0 dans les
navigateurs du personnel (FX-2). Les journaux d'accès d'un proxy inverse, d'un CDN ou de Tomcat **ne sont pas
contrôlés par le code** et contiendraient les chemins `/q/{code}` (secrets vivants) — voir R-03.

Données **non** conservées [C] : image de carte, NAM complet en clair, corps ou lien dans la file d'envoi, mots de
passe (l'identité du personnel est chez Auth0), données de navigateur (aucun renseignement de patient, jeton ou code
n'est écrit dans `localStorage`/`sessionStorage`/cookies par notre code; seules la langue et, en développement, une
identité factice).

Restriction par patient : **aucune**. Tout clinicien lit tous les patients; la réception voit la liste de tous les
patients avec courriel, téléphone, genre et adresse, et la date de naissance dans la fiche [C]. La réception reçoit
aussi les codes de lien de rendez-vous en clair, qui ouvrent le fil de messages clinique (R-27) [C].

### 3.2 Inventaire — ajouts par phase (conception)

| Phase | Nouvelles données | Sensibilité | Protection prévue |
|---|---|---|---|
| 1A | `patients.health_number_hash` (HMAC-SHA-256, clé dérivée de la clé PHI, indexé, non unique) | Très élevée (oracle d'égalité) | Jamais renvoyé ni journalisé; reconstructible |
| 1A | Échéance de carte (année, mois, source), `health_card_seen_at/_by_sub` | Moyenne | Clair |
| 1A | `first_name_key`, `last_name_key` (noms normalisés) | Élevée (identité) | Clair, indexé |
| 1A | `appointments.arrived_at, arrival_source, arrived_by_*, walk_in` | Moyenne (présence à la clinique) | Clair |
| 1A | `audit_events.actor_role` + nouvelles actions (création, recherche, carte, doublon forcé, rendez-vous vu/liste/arrivée) | Moyenne | Comme D20 |
| 1B | `appointment_previsits` (présence, aidant déclaré, échecs d'identité, verrou, **hachage** de session 30 min, étapes, version d'avis) | Moyenne | Session hachée |
| 1B | `patient_change_requests` (courriel ou téléphone proposé, mis à NULL dès la décision) | Élevée tant qu'en attente | Valeur effacée à la décision ou à l'expiration |
| 1B | `patients.demographics_confirmed_at, notice_version, notice_ack_at`; texte et version d'avis de la clinique | Faible à moyenne | Clair |
| 2 | `portal_accounts` (personne, niveau BASIC/VERIFIED, méthode de vérification, verrou) | Élevée | Clair |
| 2 | `portal_identifiers` (courriel/téléphone de connexion) | Élevée | Chiffré (contexte `portal-identifier:{id}`) + hachage à clé + masque |
| 2 | `portal_passkeys` (clé publique), `portal_challenges` (code haché), `portal_sessions` (jeton et CSRF hachés), `portal_invites` (jeton haché) | Élevée (secrets) | Hachages à clé seulement |
| 2 | Retenue de documents (date, motif, auteur) | Élevée (révèle un jugement clinique) | Clair |
| 3 | `portal_delegations` (délégué, type, fondement, portées, échéance, type et date de la pièce, note), invitations, `privacy_requests` (texte libre ≤ 2000) | Très élevée (relations familiales, fondement juridique, demandes) | Pas d'image de pièce; texte libre en clair |
| 3 | `patients.deceased_at, representation_block`; visibilité des notes | Très élevée | Clair |

### 3.3 Flux de données

Chaque flux indique : qui, comment, où, sur quel support, et quand c'est détruit.

**Phase 0**

| Flux | Description | Contenu | Protection constatée [C] | Lacune |
|---|---|---|---|---|
| FX-1 Navigateur du personnel ↔ API | JSON sur HTTPS; jeton porteur Auth0 joint seulement aux chemins de la liste blanche | Tout le dossier selon le rôle | Émetteur et audience validés; rôles relus dans `staff_members` à chaque requête; CORS limité à `CORS_ALLOWED_ORIGINS`; téléchargements avec `nosniff`, `no-store`, CSP `sandbox` | TLS non imposé par le code (déploiement); aucune CSP pour l'application web; aucun délai d'inactivité |
| FX-2 Ouverture de session du personnel | Navigateur ↔ locataire Auth0 | Nom, courriel, sujet du personnel (renseignements RH, P-39.1 [I]) | Jeton d'accès en mémoire (défaut de la bibliothèque) | **La session Auth0 (témoin) survit** : `getAccessTokenSilently()` obtient un nouveau jeton sans identifiants après un rechargement ou dans un nouvel onglet, aussi longtemps que vit la session du locataire; **fermer l'onglet n'est pas une déconnexion**; MFA, durée des jetons et de la session, verrouillage : réglés dans Auth0, non vérifiables ici |
| FX-3 Page du lien patient ↔ API | `/q/{code}` → `/api/public/q/{code}[/messages]` | Questionnaire (son titre révèle la spécialité chirurgicale, p. ex. « Suivi quotidien — chirurgie orthopédique »); date du suivi ou type, date, durée et lieu du rendez-vous; **tout le fil de messages** avec nom de la clinique et nom affiché du personnel, **chargé dès l'ouverture de la page** pour compter les non-lus; envoi de réponses et de messages (≤ 2000) | Aucun nom de patient, aucune coordonnée, aucun NAM renvoyés; `no-store`; pas de JWT accepté; 404 uniforme; `no-referrer`; limitation de débit | Code dans l'URL (historique, journaux d'infrastructure, transfert du message); pas de second facteur; nom du personnel exposé alors que le commentaire de la classe dit le contraire; lectures par lien non journalisées; tout membre du personnel qui détient le code peut répondre **au nom du patient** (journalisé `patient:link:{id}`) |
| FX-4 Courriel (SMTP) | Relais SMTP configuré par la clinique ou le fournisseur | Destinataire, nom de la clinique, prénom (≤ 40 car.), lien personnel, téléphone de la clinique, pied fixe (911, 811) | Texte brut; **STARTTLS opportuniste (activé, non exigé** : `starttls.required` absent; vérification d'identité du serveur non configurée, défaut de la bibliothèque non vérifié); consentement `GRANTED` vérifié à la mise en file et à l'envoi; heures calmes 21 h-8 h pour l'automatique; plafonds 4/jour/patient (automatique), 3/jour/cible (manuel), 300/h | Le libellé révèle « suivi après votre intervention » ou « questionnaire préalable à votre rendez-vous »; pas de traitement des rebonds; **aucune garantie de chiffrement entre le relais et la boîte du patient**; conservation du corps (lien valide compris) chez le relais selon ses propres durées (R-56) |
| FX-5 Texto (Twilio) | `POST https://api.twilio.com/...` | Numéro E.164, même texte que FX-4 | Mêmes portes; HTTPS | Lieu de traitement : **déclaration à obtenir** (le README dit États-Unis); pas de STOP ni d'accusé; corps (lien valide) conservé chez Twilio selon ses réglages (R-56); **les réponses du patient par texto** (souvent des symptômes) arrivent chez Twilio et ne sont traitées par aucun code (aucun webhook entrant) |
| FX-6 Tâches | Suivi manqué, rappels, rétention, envoi | Identifiants | Bail `job_locks` (une seule instance à la fois) | — |
| FX-7 Journaux applicatifs | Sortie standard du serveur | Identifiants, compteurs, destinataire masqué | Pour ce que notre code écrit : aucun nom, corps, NAM, code ni chemin de requête; exceptions gérées par nom de classe (constaté le 2026-11-27, non garanti par un test) | Aucun gestionnaire générique d'`Exception` : une exception non prévue est écrite par le conteneur avec son message et sa pile (contenu non vérifié; p. ex. une erreur Jackson peut citer une partie de `response_json`), A-48; hors du code : journaux du proxy/CDN |
| FX-8 Sauvegardes | **Non définies** | Toute la base | — | Lieu, chiffrement, durée, test de restauration absents |
| FX-9 Copie dans le presse-papiers | Le personnel, **réception comprise**, peut copier un lien patient | Lien (secret) | — | Le lien peut être collé au mauvais endroit (R-04) ou ouvert par la personne qui l'a copié (R-27) |
| FX-10 Analyseurs de liens et aperçus | Les passerelles de sécurité des messageries et les robots d'aperçu ouvrent les liens reçus, parfois en exécutant JavaScript | Questionnaire et **tout le fil de messages** (chargé à l'ouverture) | — | Tiers absent de la liste des sous-traitants et de l'analyse art. 78; R-29, A-51 |
| FX-11 Téléchargements et impressions du personnel | Documents téléchargés, visionneuse PDF du navigateur, files d'impression | Documents, résumés | `Content-Disposition: attachment`, `no-store` | Copies sur les postes de la clinique, hors du produit (R-58) |

**Phase 1A** : le NAM est tapé ou lu au comptoir dans un champ dédié, envoyé en `POST` dans le corps (`/api/patients/search`,
`/quick`, `/{id}/health-card`), jamais dans l'URL; le serveur calcule le hachage à clé et cherche; les réponses du
comptoir ne contiennent jamais le NAM, même masqué (décision D10); toute recherche et toute lecture de liste écrit des
lignes de journal (une par patient, dédoublonnées par jour).

**Phase 1B** : la date de naissance est tapée sur la page publique (corps `POST`), comparée en temps constant; en cas
de succès, une session de 30 minutes en mémoire du navigateur (`X-Previsit-Session`, hachée au repos) ouvre les
coordonnées **masquées**, les propositions de changement, la langue, le canal, le consentement et l'échéance de carte;
un message de plus (`PREVISIT_NUDGE`) passe par FX-4/FX-5.

**Phase 2** : chaîne de sécurité distincte `/api/portal/**`, témoin de session opaque (`__Host-`, `HttpOnly`, `Secure`,
`SameSite=Strict`, 15 min d'inactivité, 12 h absolues), en-tête CSRF; codes de connexion par courriel ou texto
(**plus de trafic vers Twilio et le relais SMTP**, hors des heures calmes); jetons d'invitation dans le **fragment**
de l'URL (non transmis aux serveurs); export PDF et FHIR R4 produit à la volée, jamais stocké, **vers l'appareil
personnel du patient**.

**Phase 3** : un tiers (délégué, représentant) lit les sections permises du dossier d'un patient; invitations au
délégué par courriel ou texto (sans nommer le patient, à valider [PO]); avis au patient.

### 3.4 Matrice des rôles et des accès

Source : `RolePermissions.java` et `AccessPolicy.java` [C]. PHYSICIAN et NURSE ont des droits **identiques**.

| Permission | ADMIN | PHYSICIAN / NURSE | RECEPTION | Ce que cela ouvre |
|---|---|---|---|---|
| `PATIENT_READ` / `PATIENT_WRITE` | ✓ | ✓ | ✓ | Liste de tous les patients, identité, coordonnées, date de naissance, contacts d'urgence; modification (le changement de courriel/téléphone remet le consentement à « inconnu » et annule les envois en attente, **mais la même personne peut le rétablir aussitôt** par les préférences de contact, R-43) |
| `PATIENT_DELETE` | ✓ | — | — | Suppression (refusée tant qu'un enregistrement existe) |
| `CLINICAL_READ` / `CLINICAL_WRITE` | ✓ | ✓ | — | Antécédents, notes, documents, réponses, alertes, suivis, messages; NAM (pose et retrait) |
| `HEALTH_NUMBER_REVEAL` | ✓ | ✓ | — | NAM complet avec motif, journalisé |
| `APPOINTMENT_READ` / `APPOINTMENT_WRITE` | ✓ | ✓ | ✓ | Rendez-vous (spécialité retirée pour la réception); liens de rendez-vous **remis en clair**, qui ouvrent tout le fil de messages du patient : `APPOINTMENT_WRITE` équivaut aujourd'hui à une lecture des messages cliniques (R-27) |
| `FORMS_READ`, `STAFF_READ`, `SETTINGS_READ` | ✓ | ✓ | ✓ | Formulaires, liste du personnel, paramètres en lecture |
| `REPORTS_READ` | ✓ | ✓ | — | Rapports agrégés |
| `AUDIT_READ`, `STAFF_MANAGE`, `SETTINGS_MANAGE` | ✓ | — | — | Journal d'accès, gestion du personnel, paramètres |
| Patient (lien `/q/{code}`) | — | — | — | Un questionnaire, l'heure et le lieu, tout le fil de messages |

Ajouts prévus : `HEALTH_CARD_CAPTURE` (1A : rechercher par NAM, poser un NAM là où il n'y en a pas, poser
l'échéance; jamais le voir, le révéler, le remplacer ni le retirer) — **attribuée à aucun rôle par défaut** jusqu'à la
décision Q1 consignée; `PORTAL_INVITE` (2) — **non attribuée à la réception** jusqu'à la décision Q8 consignée;
`PORTAL_MANAGE` pour ADMIN (2, 3); représentants légaux : ADMIN seulement.

Contrôles transversaux constatés [C] : refus par défaut (tout chemin non listé est refusé); la même table est
vérifiée ligne par ligne par un test de matrice (`AccessMatrix`); les rôles ne viennent jamais du jeton; la
désactivation d'un membre du personnel prend effet à la requête suivante; le dernier administrateur ne peut pas être
rétrogradé; le premier administrateur ne peut être amorcé que s'il n'y en a aucun (journalisé).

### 3.5 Profondeur de l'évaluation (art. 106 al. 3)

| Facteur | Constat | Effet sur la profondeur |
|---|---|---|
| Sensibilité | Renseignements de santé, NAM (identifiant unique), messages libres, mineurs | Maximale |
| Finalité | Soins et suivi (finalité principale), droits du patient (phases 2-3) | Élevée |
| Quantité | Tous les patients d'une clinique, sur des années (conservation illimitée par défaut) | Élevée |
| Répartition | Personnel de la clinique, patients, délégués (phase 3), fournisseur, 3 à 4 sous-traitants, possiblement hors Québec | Élevée |
| Support | Infonuagique, navigateurs, téléphones personnels des patients, courriel et texto | Élevée |

Conclusion : **EFVP de profondeur complète.** La petite taille d'une clinique réduit la lourdeur (pas de comité de
gouvernance exigé pour l'Annexe II, r.2 art. 8 [V]), pas l'analyse.

---

## 4. Nécessité et proportionnalité, par élément

Test appliqué (guide CAI, par analogie, et guide du Commissariat fédéral) : objectif légitime et important; lien
rationnel; atteinte minimale (aucune option moins intrusive aussi efficace); avantages supérieurs aux inconvénients.
Fondement : LRSSS art. 13 — un organisme ne recueille que les renseignements **nécessaires** à sa mission [V]; la
collecte en contravention est une infraction (art. 160 par. 2) [V].

**Chaque conclusion ci-dessous est une proposition du fournisseur.** La conclusion appartient à la clinique : elle la
consigne dans la dernière colonne (ou dans l'annexe §5). Les durées de conservation renvoient au tableau de l'annexe
§7, que la clinique remplit.

### 4.1 Tableau par élément

| Élément | Finalité précise | Pourquoi il est nécessaire | Alternative examinée → raison du rejet | Conservation | Qui y accède et pourquoi | Proposition du fournisseur | Conclusion de la clinique |
|---|---|---|---|---|---|---|---|
| Prénom, nom | Identifier le patient au comptoir, au téléphone, au suivi; prénom dans les envois | Sans nom, le personnel ne peut ni reconnaître le patient ni éviter l'erreur de dossier (R-24) | Identifiant numérique seul → rejeté : erreurs de dossier, le patient se présente par son nom. Nom de famille dans les envois → rejeté (déjà absent) | Durée du dossier (annexe §7) | Les 4 rôles : accueil et soins | Nécessaire | ____ |
| Date de naissance — usage (a) bon dossier | Distinguer les homonymes; détecter les doublons (1A) | Le nom seul ne distingue pas les homonymes | Nom seul → rejeté (homonymes); NAM → rejeté (facultatif, décision P1) | Durée du dossier | Les 4 rôles, dans la fiche | Nécessaire | ____ |
| Date de naissance — usage (b) règles d'âge | Seuil de 14 ans (A-26, art. 6 al. 4, 21-24) et de 18 ans | Le seuil des 14 ans se calcule au jour près | Année seule → rejetée (imprécise au seuil); case « mineur » saisie → rejetée (se périme, saisie en double) | Durée du dossier | Calcul du système | Nécessaire | ____ |
| Date de naissance — usage (c) facteur public (1B) | Ouvrir l'étape « préparer ma visite » sur la page du lien | Le lien seul ne prouve pas que c'est le patient | Aucun facteur → rejeté (le lien seul ouvrirait coordonnées et consentement); NAM → rejeté (oracle d'existence, A-29 art. 9.0.0.1); code à usage unique par texto → examiné, rejeté par le fournisseur (un envoi de plus, R-04, R-56) — **décision [PO]** | Rien de plus n'est conservé (comparaison seulement) | Toute personne qui détient le lien **peut tenter** la date : un proche qui la connaît passe l'étape (R-70) | Proportionné **seulement** si ce qu'elle ouvre reste masqué | ____ |
| Courriel, téléphone | Envoyer le lien et les rappels (F4) | Seulement si le patient accepte les envois | Facultatifs, lien remis sur papier ou appel → **retenu** | Durée du dossier; effacés si le patient les retire | Les 4 rôles; destinataire masqué dans la file | Facultatifs. **Aujourd'hui obligatoires : non-conformité R-52** (A-17) | ____ |
| Sexe/genre (texte libre) | **Aucune** dans le produit : aucune règle, aucun envoi, aucun calcul ne l'utilise [C] | Non démontré | Ne pas le recueillir → proposé; ne jamais le dériver du NAM | — | Les 4 rôles (dont la liste) | Facultatif et masquable par la clinique; **aujourd'hui exigé : R-52** | ____ |
| Ville, province, code postal | **Aucune** dans le produit [C] | Non démontré | Ne pas les recueillir → proposé | — | Les 4 rôles (dont la liste) | Facultatifs et masquables; **aujourd'hui exigés : R-52** | ____ |
| NAM | Voir 4.2 | **À démontrer par la clinique** (P1, Q1) | Recherche nom + date de naissance (déjà prévue) → voir 4.2 | Durée du dossier si conservé | Pose : cliniciens; révélation : cliniciens et ADMIN, motif, journal | **Non recueilli par défaut** jusqu'à P1 | ____ |
| Échéance de la carte (année-mois) | Prévenir le blocage au comptoir | Carte échue : l'arrivée passe de 30 s à 3-5 min (recherche Lespérance 2025) | Demander à chaque visite → rejeté : c'est la cause du délai; ne rien conserver → rejeté pour la même raison | Jusqu'à la carte suivante | Accueil (pose), 4 rôles (lecture) | Facultatif | ____ |
| Antécédents (allergies, médicaments, interventions, diagnostics) | Sécurité du suivi postopératoire | **À décider [CL]** : quels antécédents sont nécessaires au suivi de chaque spécialité | Aucun antécédent dans ce produit (renvoi au DMÉ de la clinique) → à peser [CL] : moins de données ici, mais double consultation; saisie libre minimale → à peser [CL] | Durée du dossier | `CLINICAL_READ` : soins | **À décider [CL]** | ____ |
| Réponses quotidiennes (suivi) | Détecter tôt une complication | Sans réponses, aucune alerte | Appels téléphoniques → rejeté par le fournisseur : moins réguliers, plus coûteux pour la clinique; mais moins de données écrites → **à peser [CL]**. Participation **facultative** : le patient en est informé et le refus est **sans conséquence sur les soins [CL]** (avis, annexe §6.1) | Suivi + durée de l'annexe §7 | `CLINICAL_READ` | Proportionné si seules les questions utiles sont posées et le contenu validé (A-53) | ____ |
| Réponses préalables (rendez-vous) | Préparer la visite | Évite la reprise des questions au comptoir | Questionnaire papier au comptoir → rejeté : saisie en double pour l'accueil | Durée du dossier (non purgeable aujourd'hui, A-10) | `CLINICAL_READ`; la réception voit l'existence et le nombre de signaux | Proportionné si contenu validé (A-53) | ____ |
| Alertes (inférées) | Attirer l'attention d'un clinicien | Repère les réponses à risque sans tout relire | Lecture manuelle de toutes les réponses → rejetée : délai de détection; aucune décision automatisée sur la personne : un humain décide; analyse art. 15 au §5.3 | Comme le suivi | `CLINICAL_READ` | Proportionné si seuils validés (A-53) | ____ |
| Messages libres | Questions du patient sans appel | Les appels interrompent l'accueil (douleur principale de la recherche) | Téléphone seulement → rejeté (interruptions); formulaire fermé → rejeté (ne couvre pas les questions imprévues) | Annexe §7 (purgeable) | `CLINICAL_READ` (et aujourd'hui toute personne qui détient un lien, R-27) | Proportionné avec un avis « pas d'urgence, pas de renseignement non nécessaire » [PO] | ____ |
| Contacts d'urgence (tiers) | Joindre un proche en cas de besoin | Seulement si le suivi peut exiger de joindre un proche | Ne pas les tenir dans ce produit (DMÉ) → **à examiner par la clinique** | Durée du dossier (non purgeable aujourd'hui) | Les 4 rôles | Facultatifs; informer le patient qu'il fournit l'information d'un tiers [PO] | ____ |
| Documents | Continuité du suivi (congé, consignes, résultats) | Le suivi s'appuie sur les consignes de congé | Garder seulement les documents remis au patient; renvoyer au DMÉ → **à examiner [CL]** | Annexe §7 (actifs non purgeables, A-10) | `CLINICAL_READ` | À décider par type de document [CL] | ____ |
| Journal d'accès | Sécurité et reddition de comptes (art. 105 al. 2 par. 3°; r.2 art. 6-7) — **ce n'est pas l'instrument de l'art. 18**, qui passe par le registre art. 265 (§5.4) | Sans journal, aucune enquête ni revue annuelle | Journal sans nom → rejeté (inutile pour enquêter); motifs en texte libre → rejeté (R-10, A-15) | Annexe §7 (12 mois minimum dans le produit) | ADMIN; auditeur (A-23) | Nécessaire | ____ |
| Adresse IP (en mémoire) | Limitation de débit anti-abus des pages publiques | Empêche l'énumération des liens | Aucune limite → rejeté; persister → rejeté (déjà le cas) | Non conservée | Système | Nécessaire | ____ |
| Arrivée (heure, source, auteur) — 1A | Remplacer la liste papier; indicateurs d'attente | Une case cochée ne permet pas le délai d'attente | Case « arrivé » sans heure → examinée, rejetée par le fournisseur (indicateurs perdus) — **décision de la clinique** | Comme le rendez-vous | Les 4 rôles | Proportionné | ____ |
| Noms normalisés — 1A | Recherche rapide, doublons | Recherche tolérante aux accents | Calcul à la volée → rejeté (impossible à indexer) | Comme le dossier | Système | Proportionné | ____ |
| Hachage à clé du NAM — 1A | Retrouver un dossier par carte | Sans index, déchiffrer chaque ligne | SHA-256 nu → rejeté (réversible par énumération); déchiffrer chaque ligne → rejeté (coûteux, plus risqué) | Comme le NAM | Système; jamais renvoyé | Proportionné **si** le NAM est jugé nécessaire (P1), avec plafond de 120 recherches/h/personne et journal | ____ |
| Identifiant de connexion, clé d'accès — 2 | Authentifier le patient | Mon dossier exige un compte | Mot de passe → rejeté (défaillance chez les aînés) | Durée du compte | Système | Proportionné | ____ |
| Méthode de vérification d'identité — 2 | Prouver le niveau VERIFIED | Ouvre tout le dossier | Copie de pièce → rejetée | Durée du compte | ADMIN | Proportionné : la **méthode**, jamais l'image | ____ |
| Type, date et révision de la pièce de représentation — 3 | Justifier l'accès d'un représentant | Fondement légal de l'accès (art. 22-26) | Copie de la pièce → rejetée par défaut [PO] | Durée de la représentation | ADMIN | Proportionné | ____ |

### 4.2 Le NAM (numéro d'assurance maladie) — analyse détaillée

**Ce que le NAM est.** Un identifiant unique de la RAMQ composé de 4 lettres (les 3 premières du nom de famille à la
naissance et la première du prénom usuel), de 6 chiffres qui sont la date de naissance (+50 au mois pour le sexe
féminin à la naissance) et de 2 caractères administratifs opaques. Conséquence : avec le nom, le prénom, la date de
naissance et le sexe en clair, **seuls les 2 derniers caractères** manquent pour reconstruire le NAM de tout patient
dont le nom actuel est le nom de naissance. Aucun algorithme public de caractère de contrôle n'existe [V absence; voir
`docs/research/health-card-and-patient-access.md`].

**Pourquoi le conserver — nécessité dans CE produit à démontrer par la clinique (P1, Q1).** Le produit ne fait
aucune facturation ni vérification d'admissibilité RAMQ et n'échange avec aucun autre établissement (annexe C) : la
facturation, si elle existe, se fait dans un autre système, et y conserver le NAM ne démontre pas qu'il faille le
conserver une seconde fois ici. Le seul usage dans le produit est, à partir de 1A, de retrouver un dossier par une
lecture de carte : c'est une **commodité**. **Alternative moins intrusive** : la recherche par nom et date de
naissance, déjà prévue en 1A. **Si la clinique ne facture pas depuis ce produit et n'a pas d'autre usage documenté du
NAM dans ce produit, elle ne le conserve pas.** Défaut du produit en 1A : **NAM non recueilli** tant que P1 n'est pas
consignée.

**Limites légales.** La carte ne peut être *exigée* que pour des services assurés (A-29 art. 9.0.0.1) et seul un
« établissement » peut la garder; une clinique ne peut pas conserver la carte physique (art. 9.1) [V]. Conserver le NAM
pour des soins non assurés (chirurgie payée en privé) est une question de **nécessité** (LRSSS art. 13) : **décision
P1 de la personne responsable** [PO].

**Règles du produit (existantes [C] ou prévues en 1A).**

| Règle | État |
|---|---|
| Facultatif partout; jamais une clé, un identifiant de connexion ni une vérification publique | Existant (facultatif) et prévu (jamais une clé) |
| Chiffré AES-256-GCM, AAD liée au patient | Existant [C] |
| Révélation complète : cliniciens et ADMIN seulement, motif obligatoire, journalisée | Existant [C] |
| Jamais dans une URL, jamais journalisé (`toString` masqué des requêtes) | Existant pour la pose; prévu pour la recherche (`POST`) |
| La réception ne le reçoit jamais, même masqué (D10) | Prévu 1A |
| Index aveugle : HMAC-SHA-256 à clé dérivée, non unique, jamais renvoyé | Prévu 1A |
| Validation de structure seulement; jamais de rejet par un « chiffre de contrôle » maison; jamais de sexe dérivé du NAM; jamais de comparaison des lettres au nom actuel | Prévu 1A (`HealthNumbers.isValid` existe) |
| Rien d'autre de la carte n'est conservé : aucune image, aucune trame de caméra, aucune charge brute de code-barres, aucun numéro de séquence | Existant (aucune image) et prévu |
| Libellés « format correct » / « expire MM-AAAA », jamais « valide » | Prévu 1A |
| **Masque en clair reconstructible** | **Lacune existante, R-01, action A-01.** Le masque raccourci de la spécification r3 (`•••• •••• ••12`, à partir de V8) garde précisément les 2 caractères qui manquent : il **ne règle pas** R-01; seul un masque absent ou chiffré le règle |

**Conclusion proposée par le fournisseur.** Le NAM n'est proportionné que si la clinique démontre sa nécessité dans
ce produit (P1), et **seulement** comme donnée facultative, chiffrée, sans masque en clair (ni l'ancien, ni le
raccourci), indexée par hachage à clé et jamais utilisée comme identifiant. Conclusion de la clinique : ____. Tant que A-01 n'est pas fait, le produit **ne doit pas
être décrit** comme protégeant le NAM au repos.

### 4.3 Décisions de nécessité que la clinique doit prendre (reportées dans l'annexe)

| # | Décision | Défaut du produit |
|---|---|---|
| Q1 | La réception peut-elle chercher par NAM, poser un NAM sur un dossier qui n'en a pas et poser l'échéance (`HEALTH_CARD_CAPTURE`) sans jamais le voir? | **Non** (permission attribuée à aucun rôle) jusqu'à la décision Q1 consignée |
| P1 | Le NAM est-il nécessaire dans ce produit (facturation depuis ce produit, autre usage documenté)? Pour des soins non assurés? | **NAM non recueilli** jusqu'à la décision P1 consignée |
| P2 | Supprimer le masque existant | Recommandé par le fournisseur : supprimer (A-01); le raccourcir ne suffit pas |
| P9 | La clinique est-elle bien un « cabinet privé de professionnel » de l'Annexe II? | Présumé; la clinique confirme |
| A-17 | Sexe/genre, adresse, courriel, téléphone : quelle finalité? | Facultatifs dès la production (A-17); la clinique peut masquer genre et adresse |
| Q8 | La réception peut-elle inviter à Mon dossier (`PORTAL_INVITE`)? | **Non** jusqu'à la décision Q8 consignée |

---

## 5. Conformité : cadre légal, fondement, avis et droits des personnes

### 5.1 Cadre applicable

| Sujet | Texte | Ce que cela exige ici |
|---|---|---|
| Loi applicable | LRSSS (R-22.1) art. 4 et Annexe II par. 1 : le « cabinet privé de professionnel » est un organisme; P-39.1 ne s'applique pas à ces renseignements (P-39.1 art. 3 par. 3) [V] | La clinique applique la LRSSS; le fournisseur applique P-39.1 à ses propres renseignements (clients, comptes) |
| Collecte | art. 13 (nécessité), art. 14 (information à la collecte : six éléments, dont la durée de conservation et le droit de restreindre l'accès) [V] | Avis de la clinique (annexe clinique, section 6); l'étape d'avis de 1B reste masquée tant que la clinique n'a pas saisi de texte |
| EFVP | art. 106 al. 1 à 4 [V]; guide MSSS 24-522-03W s. 9.3.5 [V]; guide CAI v3.1 (porte sur A-2.1 et P-39.1 seulement, utilisé **par analogie**) | Une EFVP par clinique, avant l'acquisition, proportionnée aux 5 facteurs; aucun évaluateur externe, aucune approbation, aucun dépôt ni signataire désigné par la loi [V] |
| Format structuré | art. 106 al. 2 [V]; art. 66 al. 2 [V] | Le projet doit permettre de remettre à la personne, dans un format technologique structuré et couramment utilisé, les renseignements recueillis auprès d'elle — **absent en phase 0** (R-46, action A-11) ; prévu en phase 2 (FHIR R4 + PDF) |
| Confidentialité par défaut | art. 104 [V] | Les paramètres de confidentialité d'un produit sont au niveau le plus élevé par défaut. Constat : phases 1B-3 désactivées par défaut; consentement aux communications `UNKNOWN` par défaut (aucun envoi) [C]; notes cliniques non visibles au patient par défaut (3) |
| Responsabilité | art. 99, 100, 102 [V] | Personne responsable nommée; titre et coordonnées transmis au ministre et à la CAI et publiés (art. 102) |
| Politique de gouvernance | art. 105 [V] (rôles, catégories d'utilisateurs, journalisation et sécurité, communications, **calendrier de mise à jour des produits technologiques**, incidents, plaintes, formation) | Clinique; le fournisseur fournit les éléments techniques (section 8) et le calendrier des versions |
| Registre public des produits | art. 107 + r.1 art. 10 [V, ouvert à la recherche; non relu au contre-contrôle] | Clinique publie l'entrée; texte proposé à l'annexe clinique |
| Contrat avec le fournisseur | art. 77 [V] | Écrit; clauses « sous peine de nullité » (section 7.4) |
| Hors Québec | art. 78 et 45 [V]; art. 73 non relu | Section 7.3 |
| Incidents | art. 108-110; r.1 art. 11-16 [V] | Section 11 |
| Journalisation | art. 103 « Non en vigueur »; art. 265 (registre des communications) en vigueur; r.2 art. 19 transitoire [V] | Le produit dépasse déjà l'art. 265 pour certaines lectures, mais pas toutes (R-05) |
| Gouvernance (r.2) | art. 1-2 formation à l'embauche et annuelle; art. 3 preuve du consentement; art. 5 continuité; art. 6 revue annuelle des catégories d'utilisateurs, de la journalisation, du registre art. 265 et de l'efficacité des mesures; art. 7 analyse **au moins annuelle** des accès, utilisations et communications (Annexe II); art. 8 pas de comité pour l'Annexe II; art. 12-14 destruction irréversible, contrat écrit, preuve; art. 15 calendrier de fin de vie; art. 16 personne désignée pour les normes; art. 17 évaluation des produits **au moins aux 2 ans au regard des normes de l'art. 16** (pas une révision d'EFVP) [V] | Clinique; le produit fournit les rapports utiles (actions A-24, A-25) |
| Règles particulières du dirigeant réseau de l'information | art. 97, 263 [V] | Peuvent viser les organismes, y compris les cabinets de l'Annexe II, **avec ou sans certification**; les règles actuellement applicables à l'Annexe II **n'ont pas été identifiées** — à vérifier (action A-32) |
| Sanctions | art. 159 par. 4 (défaut d'aviser un incident : 3 000 à 30 000 $ personne morale; 1 000 à 10 000 $ personne physique); art. 160 par. 7 (détenir sans respecter le ch. VII s. III, art. 99-111, qui comprend l'art. 106 : 15 000 à 150 000 $ personne morale; 5 000 à 100 000 $ personne physique); art. 161 (double pour une première récidive, **triple** ensuite); art. 162 (minimum et maximum **doublés** pour l'administrateur ou le dirigeant de la société qui exploite la clinique); art. 163 (chaque jour est une infraction distincte) [V] | Exposition de la clinique et de ses dirigeants |
| Inspection | art. 115-116 [V] | La CAI peut accéder au système, aux journaux et aux registres, et exiger une expertise aux frais de l'organisme |

### 5.2 Fondement de chaque utilisation

| Utilisation | Fondement proposé | À confirmer par |
|---|---|---|
| Dossier, suivi, alertes, rendez-vous, documents, notes (F1-F3, F5) | Mission de soins de la clinique; nécessité (art. 13) | [PO] |
| Messages et liens par courriel/texto (F4) | Nécessité pour le suivi **et** consentement aux communications enregistré (`contact_consent = GRANTED`, vérifié à l'envoi [C]) | [PO] (libellé du consentement, preuve r.2 art. 3) |
| NAM | Nécessité pour les services assurés; question ouverte pour le reste (P1) | [PO] |
| Préparation de la visite (F6) | Nécessité; consentement explicite aux communications et accusé de lecture de l'avis | [PO] |
| Mon dossier, export (F7) | Droit d'accès (art. 17-18, 32-35) et format structuré (art. 106 al. 2, art. 66 al. 2) | [PO] |
| Partage (F8) | Consentement du patient (personne de confiance); fondements légaux distincts pour les représentants (art. 22-26) | [PO] |
| Journal d'accès, rétention, rapports (F9) | Obligation de protection (art. 99) et reddition de comptes (art. 105, r.2 art. 6-7) | [PO] |

### 5.3 Avis de collecte et consentements

Le produit **ne fournit aucun texte d'avis approuvé**. Il fournit les emplacements : texte et version d'avis par
langue (1B), libellés de messages (tous marqués « à valider »), libellé de consentement aux communications. Les
contenus obligatoires de l'art. 14 sont listés dans l'annexe clinique (section 6), à rédiger par la personne
responsable. Les libellés actuels des messages révèlent qu'une intervention a eu lieu (« suivi après votre
intervention ») [C] : décision de libellé neutre à prendre (R-04, action A-17b).

### 5.4 Droits des personnes et ce que le produit offre

| Droit | Texte | Phase 0 (aujourd'hui) | Phases suivantes |
|---|---|---|---|
| Être informé, accéder | art. 17, 32-35 (réponse avec diligence et au plus tard 30 jours; silence = refus) [V] | Le personnel consulte le dossier et peut imprimer ou télécharger des documents un par un; **aucun export complet** | 2 : Mon dossier (sections derrière interrupteurs), export; 3 : liste des demandes avec échéance de 30 jours |
| Refus momentané sur avis d'un professionnel | art. 17 al. 2 [V] | Aucun mécanisme (sans objet tant que le patient ne voit rien) | 2 : retenue individuelle, documentée, datée, levée automatique; pas de délai par catégorie |
| Renseignements fournis par un tiers | art. 20 [V] | — | 2-3 : notes non affichées en v1; diffusion note par note par un clinicien [CL] |
| Connaître le nom de qui a eu accès, avec date et heure | art. 18 (en vigueur) [V] | Journal ADMIN, **incomplet** (lectures non journalisées, R-05) | 1A : rôle au moment de l'accès, lectures de rendez-vous; 2 : journal visible au patient, avec la mention qu'il n'est pas le registre officiel |
| Rectification | art. 19, 37, 67, 68 [V] | Par le personnel, sur demande | 3 : demande en ligne, liste à la personne responsable |
| Restreindre l'accès d'un intervenant | art. 7, 10 [V] | **Aucun mécanisme technique** (pas de restriction par patient) | 3 : passe par la liste des demandes; restriction technique non prévue (R-05, A-07) |
| Format structuré | art. 106 al. 2, 66 al. 2 [V] | **Absent** | 2 : FHIR R4 `Bundle` + PDF |
| Retrait du consentement aux communications | — | Le personnel l'enregistre; plus aucun envoi | 1B-2 : le patient le fait lui-même |

---

## 6. Conservation et destruction

### 6.1 Ce que le code fait [C]

- Cinq durées, en mois (1 à 1200), **nulles par défaut = conservation illimitée** : suivis fermés ou échus, documents
  supprimés logiquement, messages, notifications terminées, journal d'accès (minimum 12 mois).
- Tâche planifiée à 3 h 15 (heure de Toronto), **désactivée** (`RETENTION_PURGE_ENABLED=false`) et en **simulation**
  (`RETENTION_DRY_RUN=true`) par défaut. La suppression réelle exige une durée posée par un ADMIN **et** deux
  réglages d'exploitation. L'exécution manuelle est toujours une simulation.
- Une purge supprime par lots de 500 : les suivis avec réponses, alertes, liens, envois et chronologie; les
  documents supprimés logiquement avec leurs octets; les messages avec leurs aperçus; les notifications terminées;
  les lignes du journal d'accès. Chaque exécution écrit une ligne `retention_runs` et une ligne de journal (compteurs
  seulement); bail d'une heure.
- **Jamais purgé** : patients et identité, NAM, antécédents (même supprimés logiquement), notes (même supprimées
  logiquement, texte compris), documents actifs, rendez-vous et réponses préalables, liens de rendez-vous, contacts
  d'urgence, personnel, sauvegardes.
- La suppression d'un patient (ADMIN) est refusée tant qu'un enregistrement existe : **il n'existe aucun moyen de
  détruire un dossier complet**.

### 6.2 Conséquences et décisions

- Les durées sont **la décision de la clinique** [PO]; le fournisseur n'en impose aucune. L'annexe clinique contient
  le tableau à remplir pour chaque catégorie (y compris les tables des phases 1B à 3).
- r.2 art. 12-14 : destruction irréversible, contrat écrit pour la destruction confiée à un tiers, preuve de
  destruction [V]. Le produit produit une ligne de journal par purge (compteurs) — preuve partielle; les sauvegardes
  conservent les données purgées jusqu'à leur rotation (README [C]).
- Action A-10 : purge des éléments supprimés logiquement, des rendez-vous, réponses préalables et liens de rendez-vous,
  et un parcours de destruction d'un dossier complet avec attestation. Action A-08 : durée des sauvegardes alignée.
- Fin de contrat : le fournisseur doit remettre les renseignements gratuitement et les détruire de façon sécuritaire
  (art. 77) — **aucun export complet ni procédure de destruction de locataire n'existe** (R-15, action A-12).

---

## 7. Hébergement, communications hors Québec et sous-traitants

### 7.1 État actuel [C]

Aucun fichier des deux dépôts ne définit l'hébergeur, la région, la sauvegarde, la restauration, le chiffrement au
repos ou le TLS vers la base (`DB_URL` par défaut sans `sslmode`). Le README dit seulement « héberger la base et les
sauvegardes au Canada » et signale que Twilio traite aux États-Unis.

### 7.2 Défaut sûr exigé par cette EFVP [F]

| Élément | Défaut |
|---|---|
| Base de données, stockage des documents (dans la base), sauvegardes et copies de reprise | **Région située au Québec**, sauvegardes comprises; chiffrement au repos du disque et des sauvegardes; TLS vérifié vers la base |
| Clé `PHI_ENCRYPTION_KEY` | Gestionnaire de secrets dans la même juridiction; jamais avec les sauvegardes |
| Courriel | Relais SMTP dont les serveurs et le stockage sont au Québec, ou au Canada **avec** analyse art. 78 |
| Texto | Fournisseur canadien si disponible; Twilio seulement après analyse art. 78 et contrat (le contenu est limité : section 7.5) |
| Identité du personnel (Auth0) | Région du locataire à documenter; analyse art. 78 si hors Québec (renseignements du personnel seulement, pas de patients) |
| Accès du fournisseur à la production | Depuis le Québec; nominatif; journalisé; pour le soutien seulement |

Ce que ce défaut évite : l'analyse art. 78 et les clauses supplémentaires pour l'hébergement principal. **Lecture
probable, non tranchée** : un hébergement dans une région canadienne hors Québec (p. ex. Toronto) constitue une
conservation hors Québec qui déclenche l'art. 78 [I].

### 7.3 Ce que l'art. 78 exige si un traitement est hors Québec [V]

Avant de confier le mandat : une EFVP qui tient compte des critères de l'art. 45 — sensibilité, finalité, mesures de
protection y compris contractuelles, régime juridique de l'État de destination; le mandat n'est permis que si la
protection est « adéquate »; l'entente de l'art. 77 doit refléter les résultats. L'art. 78 vise aussi le cas où une
personne hors Québec est chargée de recueillir, utiliser, communiquer ou conserver pour l'organisme. Le texte dit que
l'organisme « doit s'assurer qu'une évaluation … a été réalisée » : une évaluation fournie par le fournisseur pourrait
servir, mais **cette lecture n'est pas éprouvée** [I]. Le fournisseur fournit un projet d'analyse par sous-traitant
(action A-13); la clinique conclut.

**Déclencheurs d'une nouvelle évaluation** : tout changement de région, d'hébergeur ou de sous-traitant; ajout d'une
reprise après sinistre ou d'une copie de sauvegarde ailleurs; accès de soutien depuis l'extérieur du Québec; nouveau
canal de communication (p. ex. messagerie instantanée).

### 7.4 Contrat clinique–fournisseur (art. 77) [V]

Écrit, et « sous peine de nullité » (le fournisseur n'étant pas un organisme) : les dispositions applicables de la loi;
les mesures de confidentialité et de protection, conformes aux règles de gouvernance (art. 90) et aux règles de
l'art. 97; l'utilisation limitée au contrat. Le fournisseur : engagements de confidentialité de son personnel avant
tout accès; n'utilise que les produits autorisés par la clinique; avise la personne responsable « sans retard » de
toute violation ou tentative; permet les vérifications; remet les renseignements gratuitement et ne les conserve pas,
les détruit de façon sécuritaire à la fin. Les sous-traitants sont déclarés et liés de la même façon. L'art. 77
exclut les contrats de prestation de services de santé (sans objet ici). **Aucun modèle n'existe encore** : action A-14.

### 7.5 Sous-traitants et contenu exact qu'ils voient

| Sous-traitant | Ce qu'il reçoit [C] | Ce qu'il ne reçoit pas [C] | Lieu | Phase |
|---|---|---|---|---|
| Hébergeur (à choisir) | **Tout** (base, documents, journaux, sauvegardes), chiffré au repos seulement si l'hébergeur le fait | — | À fixer (défaut : Québec) | 0 |
| Auth0 (identité du personnel) | Nom, courriel, sujet, événements de connexion du **personnel** | Aucun renseignement de patient | Région du locataire à documenter | 0 |
| Relais SMTP | Adresse courriel du patient, nom de la clinique, prénom (≤ 40 caractères), lien personnel (secret valide), téléphone de la clinique, pied fixe (911, 811), sujet qui indique « suivi après l'intervention » ou « questionnaire préalable » | Nom de famille, date, type ou spécialité du rendez-vous, diagnostic, réponses, NAM (test de liste blanche des variables [C]) | À choisir | 0 (+ codes de connexion et avis de sécurité en 2, invitations de délégués en 3) |
| Twilio (texto) | Numéro E.164, même texte que le courriel (sans pied) | Idem | **États-Unis** (README) | 0 (+ 2, 3) |
| Fournisseur Aftercare (soutien) | Selon les accès d'exploitation qui seront définis (aucun aujourd'hui, aucune clinique) | — | Montréal | 0 |

Remarque : le lien personnel transmis au relais et à Twilio **est** un secret d'accès au questionnaire et au fil de
messages tant que le suivi ou le rendez-vous est ouvert. Un employé du sous-traitant qui lirait les messages sortants
pourrait l'ouvrir (R-16).

### 7.6 Certification

Aucun règlement de l'art. 92 n'existe; l'interdiction de l'art. 93 n'a donc pas de prise. La Règle particulière de
2013 (maintenue par l'art. 263) vise le cabinet privé de médecin seulement pour les actifs liés à l'ancienne LPCRS
(DSQ). Le produit n'a aucun lien DSQ ni actif partagé. Le troisième critère du site quebec.ca (« déployé dans plus d'un
établissement ») est ambigu, une clinique privée n'étant pas un établissement. **Conclusion : probablement non
requise, non confirmée** [I] — le fournisseur écrit au Bureau de certification (certification@sante.quebec) et
conserve la réponse (action A-31). Avantage de la certification, si un jour elle est faite : une EFVP réalisée dans ce
processus tiendrait lieu de celle de chaque clinique (art. 106 al. 4).

---

## 8. Mesures de sécurité réellement en place (et absentes)

Seules les mesures constatées dans le code sont décrites comme existantes. Chemins en annexe A.

### 8.1 En place [C]

| Domaine | Mesure |
|---|---|
| Autorisation | Table de politique unique, **refus par défaut**, test de matrice ligne à ligne; rôles relus dans `staff_members` à chaque requête (jamais tirés du jeton); désactivation immédiate; protection du dernier administrateur |
| Authentification du personnel | Jeton Auth0 validé (émetteur, audience); sans état; jeton en mémoire dans le navigateur (défaut de la bibliothèque) |
| Caviardage | Réception : spécialité retirée des rendez-vous, suivis retirés de la liste, réponses préalables réduites à l'existence et au nombre de signaux |
| Chiffrement au champ | NAM et codes de lien : AES-256-GCM, IV aléatoire, AAD liée à la ligne; démarrage refusé sans clé de 32 octets |
| Liens patient | 256 bits d'aléa (`SecureRandom`); seul le SHA-256 sert à la recherche; même 404 pour malformé, inconnu, révoqué, échu, fermé, annulé; `no-store`; aucun JWT accepté; `no-referrer` sur la page |
| Limitation de débit publique | 60/min/IP, 30/min/code, 10 échecs puis 1/min/IP, 429 avec `Retry-After`; `X-Forwarded-For` seulement des proxys de confiance; messages patients 10/h et 30/24 h (en base) |
| Communications | Consentement vérifié à la mise en file **et** à l'envoi; remise à « inconnu » et annulation des envois si le courriel/téléphone change; heures calmes; plafonds; file sans corps ni lien; destinataire masqué; garde de démarrage si un fournisseur réel n'a pas ses identifiants; `FRONTEND_BASE_URL` en https exigé |
| Journal d'accès | Consultation du dossier, révélation du NAM avec motif, téléchargement de document, fil de messages (1re page), consultation du journal, refus d'accès (limités à un par minute par sujet et chemin), et la plupart des modifications; ajout seul **au niveau applicatif** (`@Immutable`, dépôt sans mise à jour), pas de clé étrangère (survit à la suppression du patient) |
| Documents | Type reconnu par les premiers octets; ≤ 10 Mo; téléchargement en pièce jointe, `nosniff`, `no-store`, CSP `default-src 'none'; sandbox` |
| Journaux applicatifs | Identifiants et compteurs seulement; aucune exception détaillée |
| Code tiers | Aucun script tiers, CDN, analytique ou traceur d'erreurs dans l'application web; polices intégrées |
| Profil de développement | `/dev/token` seulement en profil `local`, lié à 127.0.0.1; refus de démarrer avec `AUTH0_ISSUER_URI` ou les profils prod/staging/qa |
| Rétention | Purge à double verrou, simulation par défaut, compteurs journalisés |
| Tâches | Bail `job_locks` contre les exécutions en double |

### 8.2 Absent ou non vérifiable (chaque ligne est un risque de la section 9)

| Manque | Risque |
|---|---|
| Masque du NAM reconstructible | R-01 |
| Chiffrement au repos, sauvegardes, TLS base, hébergement, gestion de clé, restauration | R-02, R-12, R-15 |
| MFA imposée, durée de jeton, verrouillage : non visibles (Auth0); aucun délai d'inactivité web | R-07, R-08 |
| Lectures non journalisées (liste des patients, chronologie, liste de documents, réponses quotidiennes, alertes, suivis, tous les rendez-vous et réponses préalables, contacts d'urgence, équipe, préférences, notifications, boîte de messages, rapports, création de patient, régénération de lien, toutes les lectures par lien, échecs de lien); aucune IP, aucun rôle sur les lignes | R-05, R-06, R-45 |
| Journal modifiable par l'utilisateur de base de l'application; purgé par la rétention; motifs en texte libre | R-10 |
| Aucune restriction par patient | R-05 |
| Aucune limite de débit sur l'API du personnel (révélation du NAM comprise) | R-06, R-18 |
| Une seule clé, sans identifiant de clé ni rotation, pour le NAM, les codes et (1A) l'index | R-12 |
| Aucun antivirus sur les téléversements | R-17 |
| Aucune CSP pour l'application web | R-21 |
| Limites de débit en mémoire, par instance | R-19 |
| Secrets du profil `local` versionnés; `DevAuthGuard` ne bloque pas le profil `dev` | R-20 |
| Aucun export structuré | R-46 |
| Aucune alerte de sécurité (pics de refus, d'échecs de liens, de révélations) | R-47 |
| Aucun test d'intrusion indépendant | R-48 |

---

## 9. Risques : méthode et registre

### 9.1 Méthode

Grille du guide de la CAI (utilisée **par analogie**, le guide portant sur A-2.1 et P-39.1) :

- **Probabilité (P)** : 1 très peu probable · 2 peu probable · 3 probable · 4 très probable.
- **Gravité (G)**, toujours **pour les personnes concernées** (patients, proches, personnel), jamais pour la
  réputation ou les coûts de la clinique ou du fournisseur : 1 désagrément · 2 tort limité et réparable ·
  3 tort important (discrimination, détresse, atteinte à la relation de soins, fraude) · 4 tort grave ou
  irréversible (violence, divulgation d'une condition stigmatisante, atteinte à la sécurité).
- **Niveau = P × G** : 1-2 très faible · 3-4 modéré · 6-8 élevé · 9-12 très élevé · 16 inacceptable.
- **Une non-conformité à la loi est « inacceptable »** quel que soit le score : elle doit être éliminée avant la mise
  en production, pas atténuée.
- **Seuil de tolérance proposé** : aucun risque résiduel supérieur à « modéré » (≤ 4) à la mise en production d'une
  phase, sauf acceptation écrite et motivée de la clinique (section 13). La clinique peut fixer un seuil plus strict.
- « Niveau actuel » = avec les contrôles existants (code constaté ou conception de la spécification pour 1A-3).
  « Cible » = après les actions de la section 10.

Responsables : **F-ING** ingénierie du fournisseur · **F-EXP** exploitation du fournisseur · **F-DIR** direction du
fournisseur · **CL-PR** personne responsable de la clinique · **CL-DIR** plus haute autorité de la clinique ·
**CL-CL** médecin responsable · **CL-ACC** responsable de l'accueil.

Échéance : **Prod** = avant toute mise en production avec des données réelles; **1A**, **1B**, **2**, **3** = avant
l'activation de la phase.

### 9.2 Registre — phase 0 (existant) et transversal

| ID | Source et scénario | Conséquence pour les personnes | Contrôles existants | P×G actuel | Actions | Cible | Resp. | Échéance |
|---|---|---|---|---|---|---|---|---|
| R-01 | **Attaquant ou initié** lisant la base, une sauvegarde ou une réponse `/medical` : 4 lettres + 2 chiffres du masque + date de naissance + sexe = NAM complet | Vol d'identité médicale, fraude RAMQ, couplage avec d'autres bases | NAM chiffré; révélation journalisée | 3×3 = **9 très élevé** | A-01 | 1×2 = 2 | F-ING | Prod |
| R-02 | **Attaquant** (rançongiciel, identifiants d'hébergement volés) ou employé de l'hébergeur copie la base ou une sauvegarde : notes, documents, réponses, messages en clair | Divulgation massive de conditions de santé; chantage | Aucun dans le dépôt | 3×4 = **12 très élevé** | A-08, A-09, A-29 | 1×4 = 4 | F-EXP | Prod |
| R-03 | **Lien transféré, intercepté ou retrouvé** (historique, téléphone partagé, journaux du proxy ou du CDN, capture d'écran) : le porteur répond à la place du patient et lit tout le fil | Divulgation de messages de santé à un proche ou un inconnu; réponses falsifiées qui faussent le suivi | 256 bits; 404 uniforme; `no-store`; `no-referrer`; durée bornée au suivi ou au rendez-vous; révocation par réémission | 3×3 = **9 très élevé** | A-06 | 2×2 = 4 | F-ING, F-EXP | Prod |
| R-04 | **Mauvais destinataire** : courriel ou numéro mal saisi, numéro recyclé, adresse familiale partagée, lien collé dans le mauvais message (presse-papiers) | Un tiers apprend qu'une intervention a eu lieu et peut ouvrir le fil | Consentement vérifié à l'envoi; remise à « inconnu » après changement; aucun contenu clinique dans le message; prénom seulement | 3×3 = **9 très élevé** | A-17b, A-20, A-06; procédure de vérification des coordonnées (annexe) | 2×2 = 4 | F-ING, CL-ACC | Prod |
| R-05 | **Membre du personnel curieux** ouvre le dossier d'un voisin, d'un collègue, d'une personnalité; la plupart des lectures ne laissent aucune trace | Atteinte à la vie privée, discrimination, perte de confiance dans les soins | Rôles; journal de la consultation du dossier et de la révélation du NAM | 3×3 = **9 très élevé** | A-02, A-23, A-24, A-07; engagements de confidentialité et formation (annexe) | 2×2 = 4 | F-ING, CL-PR | Prod |
| R-06 | **Personnel imprudent ou compte compromis** exporte la liste complète des patients (`GET /api/patients` sans pagination ni journal ni limite) | Divulgation des coordonnées et dates de naissance de toute la clientèle | Authentification | 2×4 = **8 élevé** | A-03, A-05, A-02 | 1×4 = 4 | F-ING | Prod |
| R-07 | **Attaquant** obtient un compte du personnel (hameçonnage, réutilisation de mot de passe); MFA non imposée par le produit; aucune déconnexion pour inactivité | Accès à tout le registre selon le rôle, y compris révélations de NAM | Rôles relus à chaque requête; désactivation immédiate | 3×4 = **12 très élevé** | A-04, A-05, A-27 | 1×4 = 4 | F-ING, F-EXP, CL-PR | Prod |
| R-08 | **Personnel imprudent** : poste de l'accueil laissé ouvert, comptes partagés à l'accueil | Lecture par un patient ou un tiers; journal faux (mauvais auteur) | Aucun | 3×3 = **9 très élevé** | A-04; interdiction des comptes partagés (annexe) | 2×2 = 4 | F-ING, CL-DIR | Prod |
| R-09 | **Appareil perdu ou volé** (portable ou téléphone d'un membre du personnel), avec documents téléchargés ou session ouverte | Divulgation des documents téléchargés; accès tant que la session vit | Aucun stockage de renseignement patient par notre code dans le navigateur; jeton en mémoire | 2×3 = **6 élevé** | A-04; chiffrement du disque, verrouillage, effacement à distance, gestion des téléchargements (annexe) | 1×3 = 3 | CL-DIR | Prod |
| R-10 | **Initié ou attaquant** efface ou modifie des lignes du journal; motifs en texte libre contenant des renseignements | Abus impossible à prouver; renseignements de santé dans un journal largement conservé | Ajout seul au niveau applicatif | 2×3 = **6 élevé** | A-15 | 1×3 = 3 | F-ING | Prod |
| R-11 | **Conservation illimitée par défaut**; dossiers complets, notes supprimées et antécédents supprimés jamais détruits; sauvegardes non alignées | Exposition qui grandit avec le temps; droits non respectés | Purge à double verrou pour 5 catégories | 4×2 = **8 élevé** | A-10, A-08; durées décidées par la clinique (annexe) | 1×3 = 3 | F-ING, CL-PR | Prod |
| R-12 | **Compromission de la clé unique** `PHI_ENCRYPTION_KEY` (NAM, codes de lien, index 1A) sans rotation | Tous les NAM et tous les liens actifs exposés | Démarrage refusé sans clé; préfixe `v1:` | 2×4 = **8 élevé** | A-09 | 1×4 = 4 | F-ING, F-EXP | Prod |
| R-13 | **Communication hors Québec** (Twilio : États-Unis; hébergeur, Auth0, relais SMTP non définis) sans analyse art. 78 ni entente reflétant ses résultats | Renseignements soumis à un régime juridique étranger sans protection adéquate démontrée | Contenu des messages limité (section 7.5) | **Inacceptable (non-conformité)** | A-08, A-13, A-14 | Conforme | F-DIR, CL-PR | Prod |
| R-14 | **Aucun contrat art. 77** entre clinique et fournisseur | Contrat nul; aucune obligation d'aviser « sans retard », de restituer ni de détruire | Aucun | **Inacceptable (non-conformité)** | A-14 | Conforme | F-DIR, CL-DIR | Prod |
| R-15 | **Défaillance du fournisseur** (faillite, départ du seul développeur, panne prolongée, perte de clé, rançongiciel) | Suivi postopératoire interrompu; données inaccessibles ou non restituées | Aucun export complet; aucune procédure | 2×4 = **8 élevé** | A-12, A-08, A-09 | 1×4 = 4 | F-DIR, F-EXP | Prod |
| R-16 | **Sous-traitant d'envoi** compromis ou employé curieux lit les messages sortants (prénom, nom de la clinique, lien valide) | Ouverture du fil par un inconnu; déduction d'une intervention | Aucun nom de famille, date, type ni diagnostic dans les messages (test de liste blanche) | 2×3 = **6 élevé** | A-06, A-13 | 2×2 = 4 | F-ING, F-DIR | Prod |
| R-17 | **Attaquant** téléverse ou fait téléverser un fichier piégé (PDF) | Compromission du poste du personnel puis du registre | Reconnaissance du type; `sandbox` au téléchargement | 2×3 = **6 élevé** | A-16 | 1×3 = 3 | F-ING | Prod |
| R-18 | **Compte du personnel abusé** : révélations de NAM en rafale (aucune limite de débit côté personnel) | Collecte de NAM | Motif obligatoire; journal | 2×3 = **6 élevé** | A-05, A-24 | 1×3 = 3 | F-ING | Prod |
| R-19 | **Limitation de débit** en mémoire par instance; proxys de confiance non configurés → tous les patients partagent une adresse | Patients bloqués (disponibilité) ou limites contournées | Avertissement au démarrage | 2×2 = **4 modéré** | A-21 | 1×2 = 2 | F-EXP | Prod |
| R-20 | **Erreur d'exploitation** : profil `local`/`dev` avec secrets versionnés en production | Jetons forgeables, clé PHI publique | `DevAuthGuard` (bloque prod/staging/qa et un émetteur Auth0) | 1×4 = **4 modéré** | A-19 | 1×4 = 4 (accepté) | F-ING, F-EXP | Prod |
| R-21 | **Injection de script** dans l'application web, aggravée par l'absence de CSP | Lecture de tout ce que la session du personnel voit | Échappement par défaut d'Angular; aucun script tiers | 1×4 = **4 modéré** | A-18 | 1×3 = 3 | F-ING, F-EXP | Prod |
| R-22 | **Porteur du lien** voit le nom affiché du membre du personnel qui a écrit | Renseignement du personnel divulgué à un tiers qui détient le lien | Aucun | 2×1 = **2 très faible** | A-22 [PO] | 2×1 = 2 | F-ING | 1B |
| R-23 | **Panne au milieu d'un envoi** : un message en double | Désagrément | Réservation atomique de la file | 2×1 = **2 très faible** | — (accepté) | 2 | — | — |
| R-24 | **Erreur de dossier** : la réception choisit un homonyme ou crée un doublon (aucune détection aujourd'hui) | Renseignements d'un patient versés au dossier d'un autre; soins sur de mauvaises données | Aucun en phase 0 | 3×3 = **9 très élevé** | Phase 1A (candidats avec date de naissance, 409 `POSSIBLE_DUPLICATE` / `HEALTH_NUMBER_IN_USE`, annulation, journal) | 2×2 = 4 | F-ING | 1A |
| R-25 | **Renseignement inexact** : questionnaire rempli par un aidant, seuils d'alerte non validés | Complication non détectée ou fausse alerte | Contenu marqué « espace réservé » | 2×4 = **8 élevé** | Validation clinique [CL]; mention « rempli par un proche » (1B) | 1×4 = 4 | CL-CL | Prod |
| R-26 | **Contenu excessif** dans les messages libres et les notes (urgence écrite par message, renseignements sur des tiers) | Prise en charge tardive d'une urgence; renseignements de tiers conservés | Pied 911/811 dans les courriels | 3×2 = **6 élevé** | Avis à l'écran de message (texte [PO]); A-26 pour les mineurs | 2×2 = 4 | CL-PR, F-ING | Prod |
| R-41 | **Mineur de 14 à 17 ans** : le courriel ou le téléphone au dossier est celui d'un parent; le lien, les rappels et le fil arrivent au parent (contraception, santé mentale, IVG) | Divulgation d'un soin confidentiel à un parent sans l'avis prévu à l'art. 24; risque pour la sécurité de l'adolescent | Aucun | 3×4 = **12 très élevé** | A-26; décision P4 [PO] | 1×4 = 4 | F-ING, CL-PR | Prod |
| R-43 | **Litige familial** : un ex-conjoint appelle la réception pour « mettre à jour » le courriel ou le téléphone, ou partage l'adresse familiale; contacts d'urgence périmés | Redirection des liens et du fil vers un proche hostile | Changement de coordonnées → consentement remis à « inconnu » et envois annulés | 3×3 = **9 très élevé** | Procédure d'identification avant changement (annexe); phase 1B (proposition appliquée au comptoir seulement) | 2×3 = 6 | CL-ACC, CL-PR | Prod |
| R-44 | **Fournisseur** : données de production utilisées en développement ou consultées au soutien sans trace | Divulgation hors de la clinique | Engagement [F]; données de démonstration synthétiques | 1×4 = **4 modéré** | A-28 | 1×3 = 3 | F-DIR | Prod |
| R-45 | **Lectures par lien et échecs de lien non journalisés** | Le patient ne peut savoir qui a utilisé son lien; incident non détecté | Aucun | 3×2 = **6 élevé** | A-02, A-27 | 1×2 = 2 | F-ING | Prod |
| R-46 | **Aucun export structuré** (art. 106 al. 2) | Droit à la portabilité non servi | Téléchargement document par document | **Inacceptable (non-conformité)** | A-11 | Conforme | F-ING | Prod |
| R-47 | **Incident non détecté ou non déclaré** (aucune alerte de sécurité, aucune procédure écrite) | Personnes non avisées d'un risque de préjudice sérieux | Refus d'accès journalisés | 3×3 = **9 très élevé** | A-27; section 11; registre de la clinique | 2×2 = 4 | F-EXP, CL-PR | Prod |
| R-48 | **Vulnérabilité inconnue** (aucun test d'intrusion, aucune analyse des dépendances) | Toute fuite décrite ci-dessus | Tests automatisés de sécurité et de matrice | 2×4 = **8 élevé** | A-29 | 2×3 = 6 (accepté jusqu'au test suivant) | F-DIR | Prod |
| R-49 | **Clinique** : personnel non formé, sans engagement de confidentialité, sans revue annuelle (r.2 art. 1-2, 6-7) | Risques R-05, R-08, R-43 accrus | Aucun dans le produit | **Inacceptable (non-conformité, clinique)** | Annexe clinique, sections 3 et 10; A-24 | Conforme | CL-DIR | Prod |
| R-50 | **Personnel imprudent** : écran de l'accueil visible depuis la salle d'attente, noms et heures lus à voix haute | Un patient apprend qui est soigné à la clinique | Aucun | 3×2 = **6 élevé** | Orientation de l'écran, filtre (annexe); écrans du comptoir minimaux (1A) | 2×2 = 4 | CL-ACC | Prod |

### 9.3 Registre — phase 1A (accueil et carte)

| ID | Source et scénario | Conséquence | Contrôles prévus (spécification) | P×G | Actions | Cible | Resp. | Échéance |
|---|---|---|---|---|---|---|---|---|
| R-60 | **Personnel curieux** teste des NAM devinés dans la recherche (l'index est un oracle d'égalité) | Savoir si une personne est patiente de la clinique | `HEALTH_CARD_CAPTURE`; 120 recherches/h/personne; une ligne de journal par résultat; revue annuelle (r.2 art. 7) | 2×3 = **6 élevé** | A-40, A-24 | 1×3 = 3 | F-ING, CL-PR | 1A |
| R-61 | **Plus de personnes manipulent le NAM** (réception) et le NAM est recueilli pour des soins non assurés | Collecte non nécessaire (art. 13) | NAM facultatif; jamais affiché à la réception, même masqué | 3×2 = **6 élevé** | Décisions Q1 et P1 | 2×2 = 4 | CL-PR | 1A |
| R-62 | **NAM tapé au mauvais endroit** (barre de recherche → `?q=` dans l'URL, journaux, historique), mal lu (Verr. Maj, disposition du clavier) | NAM dans des journaux d'infrastructure ou l'historique | Champ dédié; `POST`; boîte vidée à l'envoi; page patients n'écrit jamais un terme en forme de NAM dans `?q=`; normalisation | 2×3 = **6 élevé** | A-40; essai avec de vraies cartes (Q6) | 1×3 = 3 | F-ING | 1A |
| R-63 | **Lecteur** qui envoie plus que le NAM (noms, date de naissance du code 2D) | Collecte excessive | Seule la première sous-chaîne au format NAM est gardée en mémoire; le reste est jeté; aucun analyseur | 1×2 = **2 très faible** | A-40 | 2 | F-ING | 1A |
| R-65 | **Lien de rendez-vous** valide jusqu'à la fin de la journée (au lieu de l'heure du début) | Fenêtre d'exposition légèrement plus longue (R-03) | Bornée à la journée; statuts fermés y mettent fin | 2×2 = **4 modéré** | — (accepté) | 4 | CL-PR | 1A |
| R-67 | **Index dérivé de la même clé** que le NAM | Aucun ajout pour qui a la clé; reconstruction par énumération impossible sans la clé | HMAC à clé; non unique; reconstructible | 1×3 = **3 modéré** | A-09 (clé d'index distincte en option, Q4) | 3 | F-ING | 1A |

### 9.4 Registre — phase 1B (préparer ma visite)

| ID | Source et scénario | Conséquence | Contrôles prévus | P×G | Actions | Cible | Resp. | Échéance |
|---|---|---|---|---|---|---|---|---|
| R-70 | **Proche qui connaît la date de naissance** et détient le lien passe l'étape d'identité : voit les coordonnées masquées, change la langue, le canal, **retire le consentement**, propose des coordonnées | Le patient cesse de recevoir ses liens; fausse proposition | Valeurs masquées seulement; propositions appliquées par le personnel au comptoir; 5 essais; journal par étape | 3×2 = **6 élevé** | A-41 (avis au patient lors d'un retrait de consentement fait par lien [PO]) | 2×2 = 4 | F-ING, CL-PR | 1B |
| R-71 | **Quiconque détient le lien** verrouille l'étape d'identité par 5 erreurs | Désagrément (le comptoir prend le relais) | Verrou limité aux étapes de préparation; questionnaire et messages fonctionnent | 2×1 = **2 très faible** | — | 2 | — | 1B |
| R-72 | **Avis ou consentement non validé** publié | Collecte non conforme à l'art. 14 | Étape masquée tant que la clinique n'a pas saisi un texte et une version | Inacceptable si activé sans texte validé; **très faible** avec le contrôle | Texte validé [PO] | Conforme | CL-PR | 1B |
| R-73 | **Mode aidant** : un tiers non vérifié remplit et lit | Inexactitude (R-25); renseignements vus par l'aidant | Déclaré, conservé, affiché au comptoir | 3×2 = **6 élevé** | Libellé [PO] | 2×2 = 4 | CL-PR | 1B |
| R-74 | **Adresse partagée de la salle d'attente** ou proxys non configurés | Blocage des patients | 120/min/IP; échecs d'identité ne chargent pas le compteur d'échecs; **proxys de confiance obligatoires** avant activation | 2×2 = **4 modéré** | A-21, A-41 | 1×2 = 2 | F-EXP | 1B |
| R-75 | **Second rappel** (`PREVISIT_NUDGE`) | Plus de messages, donc plus de risque R-04 | Plafond de 4 automatiques/jour; heures calmes; non envoyé si préparé | 2×2 = **4 modéré** | — | 4 | — | 1B |

### 9.5 Registre — phase 2 (Mon dossier)

| ID | Source et scénario | Conséquence | Contrôles prévus | P×G | Actions | Cible | Resp. | Échéance |
|---|---|---|---|---|---|---|---|---|
| R-80 | **Attaquant** : échange de carte SIM, interception de texto, numéro recyclé → prise du compte | Lecture du dossier, export | BASIC limité; VERIFIED exige une vérification en personne; étape renforcée (clé d'accès ou code frais < 10 min) pour l'export, les coordonnées et la connexion; avis de sécurité sur l'autre canal; verrou à 10 échecs | 2×4 = **8 élevé** | A-42 (promouvoir la clé d'accès; alerte sur changement d'identifiant) | 2×3 = 6 (acceptation écrite requise) | F-ING, CL-PR | 2 |
| R-81 | **Vérification d'identité au comptoir faible** (carte sans photo pour les moins de 14 ans et, par défaut, 75 ans et plus; proche qui se présente) | Tout le dossier ouvert à la mauvaise personne | Méthodes fermées (`PHOTO_ID`, `HEALTH_CARD_WITH_PHOTO`, `KNOWN_TO_CLINIC`); une carte sans photo n'est pas une méthode; journal; avis au patient | 2×4 = **8 élevé** | Procédure et formation (annexe); décision §16.3-3 [PO] | 1×4 = 4 | CL-PR, CL-ACC | 2 |
| R-82 | **Fichier exporté** sur un appareil partagé, perdu, ou transmis | Divulgation hors du contrôle de la clinique | Étape renforcée; jamais stocké sur le serveur; avertissement | 3×3 = **9 très élevé** | Avertissement validé [PO]; risque assumé par la personne informée | 2×3 = 6 (acceptation écrite) | CL-PR | 2 |
| R-83 | **Résultat vu avant la revue** par le clinicien | Détresse, mauvaise interprétation | Sections médicales et documents désactivés par défaut; retenue individuelle datée (art. 17) | 2×3 = **6 élevé** | Règles de retenue [CL][PO] | 1×3 = 3 | CL-CL | 2 |
| R-84 | **Renseignements de tiers** dans les documents (art. 20) | Divulgation d'un tiers | Notes non affichées en v1; documents sur interrupteur | 2×3 = **6 élevé** | Règle de revue [CL] | 1×3 = 3 | CL-CL | 2 |
| R-85 | **Journal incomplet** présenté au patient; noms du personnel montrés | Fausse assurance; harcèlement d'un employé | Mention « pas le registre officiel »; `actor_sub` jamais renvoyé | 3×2 = **6 élevé** | A-02 avant activation; décision P6 | 2×2 = 4 | F-ING, CL-PR | 2 |
| R-86 | **Nouvelle surface d'attaque** (énumération par l'envoi de codes, CSRF, fixation de session) | Prise de compte, découverte de qui est patient | Chaîne séparée; réponse 202 uniforme avec durée minimale de 400 ms; plafonds; CSRF; témoin `__Host-` `SameSite=Strict`; 404 pour un patient étranger | 2×4 = **8 élevé** | A-29 (test d'intrusion avant activation), A-42 | 1×4 = 4 | F-ING, F-DIR | 2 |
| R-89 | **Arrivée autonome** avec un code statique à 4 chiffres | Fausse présence | Désactivée; 3 essais | 2×1 = **2 très faible** | Décision Q9 | 2 | CL-DIR | 2 |

### 9.6 Registre — phase 3 (partage)

| ID | Source et scénario | Conséquence | Contrôles prévus | P×G | Actions | Cible | Resp. | Échéance |
|---|---|---|---|---|---|---|---|---|
| R-90 | **Litige familial, contrainte** : un conjoint violent force un octroi; délégation oubliée après une rupture | Surveillance du patient; violence | Révocation immédiate; échéance obligatoire (90 jours par défaut, 12 mois au plus); journal visible du patient; avis | 2×4 = **8 élevé** | Octroi assisté seulement à la demande du patient, en privé (annexe); A-43 | 2×3 = 6 (acceptation écrite) | CL-PR | 3 |
| R-91 | **Mineur de 14 à 17 ans** : un parent garde l'accès après 14 ans; un adolescent délègue | Divulgation d'un soin confidentiel | Fin automatique à 14 ans (tâche + vérification à chaque requête); art. 24 consigné par un ADMIN; délégation par un mineur désactivée | 2×4 = **8 élevé** | Procédure art. 24 [PO] | 1×4 = 4 | CL-PR | 3 |
| R-92 | **Fausse pièce de représentation** (tutelle, mandat); situation DPJ | Accès d'une personne sans droit | ADMIN seulement; type, date et date de revue; blocage `representation_block` | 2×4 = **8 élevé** | Procédure de vérification [PO] | 1×4 = 4 | CL-PR | 3 |
| R-93 | **Invitation au délégué** reçue par la mauvaise personne | Un tiers apprend qu'une personne est patiente | Texte sans nom du patient; l'identifiant doit correspondre à l'acceptation | 2×3 = **6 élevé** | Libellé [PO] | 1×3 = 3 | CL-PR | 3 |
| R-94 | **Décès** : accès qui se poursuit; demandes d'héritiers | Divulgation après décès | Tout accès prend fin; demandes à la personne responsable (art. 27-31) | 1×3 = **3 modéré** | — | 3 | CL-PR | 3 |
| R-95 | **Demande d'accès ou de rectification non traitée** dans les 30 jours (silence = refus, art. 34) | Droit non respecté | Liste avec date d'échéance, « En retard » | 2×3 = **6 élevé** | Procédure (annexe) | 1×3 = 3 | CL-PR | 3 |
| R-96 | **Octroi assisté** : code lu à voix haute dans la salle d'attente; consentement mal documenté | Octroi contesté | Code envoyé au contact du patient; journal « desk-assisted » | 2×3 = **6 élevé** | Décision §22.2-5 [PO] | 1×3 = 3 | CL-PR | 3 |

### 9.7 Réévaluation de la nécessité et de la proportionnalité après atténuation

Avec les actions de la section 10 faites, chaque élément de la section 4 reste nécessaire et proportionné, **sauf** :
le masque en clair du NAM (à supprimer, A-01), les champs sexe/genre et adresse (finalité à démontrer, A-17), la
conservation illimitée (à remplacer par des durées décidées, A-10). Les phases 2 et 3 restent proportionnées
seulement si les interrupteurs restent désactivés jusqu'aux décisions de la personne responsable.

---

## 10. Plan d'action

Gravité d'ingénierie : **Critique** (bloque la production), **Élevée**, **Moyenne**, **Faible**. La liste technique
détaillée pour l'équipe de développement est dans `README.md` (« Engineering actions the EFVP requires »).

| ID | Action | Risques | Gravité | Resp. | Échéance |
|---|---|---|---|---|---|
| A-01 | Supprimer le masque en clair du NAM (nouvelle migration qui vide la colonne; ne plus renvoyer le masque dans `/medical`; afficher « NAM au dossier »; masque calculé seulement dans la révélation journalisée) | R-01 | Critique | F-ING | Prod |
| A-02 | Journaliser toutes les lectures de renseignements d'un patient (liste en 8.2), y compris par lien et les échecs, avec rôle | R-05, R-45, R-85 | Critique | F-ING | Prod |
| A-03 | Pagination et recherche côté serveur de la liste des patients; données minimales par ligne; journal par patient listé | R-06 | Élevée | F-ING | Prod |
| A-04 | MFA imposée (locataire Auth0 + vérification `amr` par l'API), durée de jeton courte, verrouillage pour inactivité dans l'application web | R-07, R-08, R-09 | Critique | F-ING, F-EXP | Prod |
| A-05 | Limites de débit et détection d'anomalies côté personnel (révélation du NAM, lectures massives) | R-06, R-18 | Élevée | F-ING | Prod |
| A-06 | Durcissement des liens : retrait des codes des journaux d'infrastructure, révocation sans réémission, durée de vie plafonnée, décision sur la portée du fil | R-03, R-04, R-16 | Élevée | F-ING, F-EXP | Prod |
| A-07 | Option de restriction par équipe soignante, avec accès d'urgence motivé et journalisé | R-05 | Moyenne | F-ING | 2 |
| A-08 | Référentiel de déploiement : région au Québec (sauvegardes comprises), chiffrement au repos, TLS vérifié vers la base, durée des sauvegardes, test de restauration | R-02, R-11, R-13, R-15 | Critique | F-EXP | Prod |
| A-09 | Gestion de clé : gestionnaire de secrets, identifiant de clé, rotation et rechiffrement, procédure écrite | R-02, R-12, R-15 | Élevée | F-ING, F-EXP | Prod |
| A-10 | Rétention complète : purge des éléments supprimés logiquement, des rendez-vous, réponses préalables et liens; destruction d'un dossier complet avec attestation | R-11 | Élevée | F-ING | Prod |
| A-11 | Export structuré par patient (FHIR R4 + PDF) déclenché par le personnel | R-46 | Critique | F-ING | Prod |
| A-12 | Export complet de la clinique et destruction attestée en fin de contrat; plan de sortie | R-15 | Élevée | F-ING, F-DIR | Prod |
| A-13 | Analyse art. 78 et 45 par sous-traitant (projet pour la clinique) | R-13, R-16 | Critique | F-DIR | Prod |
| A-14 | Modèle de contrat art. 77 avec toutes les clauses obligatoires et la liste des sous-traitants | R-13, R-14 | Critique | F-DIR | Prod |
| A-15 | Journal infalsifiable : droits de base séparés, déclencheur, chaîne de hachage ou copie externe; motifs en liste fermée | R-10 | Élevée | F-ING | Prod |
| A-16 | Analyse antivirus des téléversements | R-17 | Moyenne | F-ING | Prod |
| A-17 | Sexe/genre et adresse facultatifs (D11), finalité à décider [PO] | §4 | Moyenne | F-ING | 1A |
| A-17b | Libellés de messages neutres en option (« votre suivi » sans « intervention »), décision [PO] | R-04 | Moyenne | F-ING | Prod |
| A-18 | CSP, HSTS et en-têtes de sécurité pour l'application web | R-21 | Moyenne | F-EXP | Prod |
| A-19 | Durcir `DevAuthGuard` (bloquer `dev`, exiger l'adresse de bouclage) et contrôle d'intégration continue sur les profils | R-20 | Faible | F-ING | Prod |
| A-20 | Traitement des STOP et des rebonds (détection d'un mauvais destinataire) | R-04 | Moyenne | F-ING | Prod |
| A-21 | Limitation de débit partagée entre instances; démarrage refusé en production derrière un proxy sans proxys de confiance | R-19, R-74 | Faible | F-ING | 1B |
| A-22 | Ne plus montrer le nom du personnel au porteur du lien (ou rôle seulement), décision [PO] | R-22 | Faible | F-ING | 1B |
| A-23 | Rôle de vérificateur en lecture du journal, attribuable à la personne responsable sans droits d'administration | R-05 | Moyenne | F-ING | Prod |
| A-24 | Rapport annuel des accès (r.2 art. 6-7) : accès par personne, révélations, recherches par NAM, doublons forcés | R-05, R-18, R-60 | Moyenne | F-ING | Prod |
| A-25 | Aide au registre des communications (art. 265) : enregistrement des communications à l'extérieur (exports, documents transmis) | §5.1 | Moyenne | F-ING | 2 |
| A-26 | Protections des 14-17 ans : âge calculé, avertissement si la coordonnée au dossier peut être celle d'un parent, champ « titulaire de la coordonnée », pas d'envoi automatique sans confirmation | R-41 | Élevée | F-ING, CL-PR | Prod |
| A-27 | Alertes de sécurité (pics de refus, d'échecs de liens, de 429, de révélations) et procédure d'incident écrite | R-07, R-45, R-47 | Élevée | F-EXP | Prod |
| A-28 | Règle « aucune donnée de production en développement ou en test »; accès de soutien nominatif et journalisé | R-44 | Moyenne | F-DIR, F-EXP | Prod |
| A-29 | Test d'intrusion indépendant en boîte blanche (référence TGV S16.03) avant la production et avant la phase 2; analyse des dépendances en continu | R-02, R-48, R-86 | Élevée | F-DIR | Prod, 2 |
| A-30 | Gouvernance P-39.1 du fournisseur : responsable de la protection des renseignements nommé, politique publiée, procédure d'avis aux cliniques | R-14, R-47 | Élevée | F-DIR | Prod |
| A-31 | Écrire au Bureau de certification et conserver la réponse | §7.6 | Moyenne | F-DIR | Prod |
| A-32 | Repérer les règles particulières du dirigeant réseau (art. 97) applicables aux cabinets de l'Annexe II | §5.1 | Moyenne | F-DIR, CL-PR | Prod |
| A-40 | Vérifier sur le code livré les contrôles 1A (D10 aucun NAM à la réception; `POST` seulement; `toString` masqué; plafond 120/h; journal par lot; `no-store`; boîte vidée) | R-60 à R-63 | Élevée | F-ING | 1A |
| A-41 | Préalables 1B : proxys de confiance, texte d'avis validé, en-tête CORS, comparaison en temps constant; avis au patient lors d'un retrait de consentement par lien | R-70, R-72, R-74 | Élevée | F-ING, F-EXP | 1B |
| A-42 | Préalables 2 : décisions §16.3 de la spécification, A-02 fait, test d'intrusion, essais de session (15 min / 12 h), promotion de la clé d'accès | R-80, R-85, R-86 | Critique | F-ING, CL-PR | 2 |
| A-43 | Préalables 3 : décisions §22.2 de la spécification | R-90 à R-96 | Critique | CL-PR | 3 |

Suivi : la clinique inscrit le responsable nommé et la date dans l'annexe (section 10). Les risques résiduels
supérieurs au seuil ont un propriétaire nommé à la clinique; la haute direction en est informée (section 13).

---

## 11. Incidents de confidentialité

### 11.1 Obligations [V]

- Prendre les mesures raisonnables pour diminuer le risque de préjudice et éviter de nouveaux incidents (art. 108).
- Évaluer le risque de préjudice sérieux (sensibilité, conséquences appréhendées, probabilité), **en consultant la
  personne responsable** (art. 109).
- S'il y a risque de préjudice sérieux : aviser « avec diligence » le ministre, la CAI et chaque personne concernée;
  contenu des avis : r.1 art. 11-14.
- Tenir un registre des incidents (art. 110), contenu r.1 art. 15, conservé **au moins 5 ans** (r.1 art. 16).
- Ne pas aviser : 3 000 à 30 000 $ (personne morale), art. 159 par. 4; chaque jour compte (art. 163).

### 11.2 Partage des rôles

| Étape | Fournisseur | Clinique |
|---|---|---|
| Détection | Alertes techniques (A-27); avis par un sous-traitant | Signalement du personnel, d'un patient |
| Avis | À la personne responsable de la clinique **« sans retard »** (art. 77), par téléphone et par écrit, avec ce qui est connu : date, nature, renseignements et personnes touchés, mesures prises | — |
| Confinement | Révocation des jetons et liens, rotation de clé, blocage de comptes, conservation des preuves (journaux, horodatages) | Désactivation de comptes du personnel; changement de procédures |
| Évaluation du préjudice | Fournit les faits techniques (quelles tables, quelles lignes, quelle période, qui) | **Décide**, en consultant la personne responsable (art. 109) |
| Avis au ministre, à la CAI, aux personnes | Aide (listes, coordonnées, gabarit) | **Fait les avis** |
| Registre | Tient son propre registre d'incidents (P-39.1) | Tient le registre art. 110 |
| Leçons | Mise à jour de cette EFVP (section 12) | Mise à jour de son annexe |

Outils techniques disponibles aujourd'hui pour confiner [C] : désactiver un membre du personnel (effet immédiat);
réémettre le code d'un suivi ou d'un rendez-vous (révoque l'ancien); fermer un suivi ou annuler un rendez-vous (rend le
lien inutilisable). **Manquent** : révocation de tous les liens d'un patient ou de la clinique d'un coup, révocation
sans réémission, rotation de clé (A-06, A-09).

Scénarios types à répéter une fois par an (exercice sur table) : lien envoyé au mauvais numéro (R-04); poste volé
(R-09); compte du personnel hameçonné (R-07); base copiée (R-02); sous-traitant d'envoi compromis (R-16).

---

## 12. Contrôle des changements

### 12.1 Ce que la loi exige

L'art. 106 se redéclenche pour un projet d'acquisition, de développement ou de **refonte**; « refonte » n'est pas
définie et aucune décision n'a été trouvée sur le point de savoir si une version du fournisseur en est une pour chaque
clinique [I]. La r.2 art. 17 impose une évaluation des produits technologiques au regard des normes de l'art. 16 au
moins aux 2 ans et à chaque changement d'une règle de l'art. 97 : **ce n'est pas une révision d'EFVP** [V]. Par bonne
pratique, le fournisseur livre une **EFVP delta** à chaque changement ci-dessous, et la clinique l'adopte.

### 12.2 Changements qui obligent une mise à jour de ce document (et une EFVP delta pour les cliniques)

1. Toute nouvelle catégorie de renseignements, ou une nouvelle colonne contenant des renseignements personnels.
2. Tout nouveau destinataire : sous-traitant, catégorie d'utilisateurs, tiers (délégués), système externe.
3. Tout changement de lieu : hébergeur, région, sauvegarde, reprise après sinistre, accès de soutien depuis
   l'extérieur du Québec (aussi : **nouvelle analyse art. 78**).
4. Toute nouvelle surface publique (point d'accès sans authentification du personnel) ou nouveau mode
   d'authentification.
5. Toute nouvelle permission, ou un changement de la matrice des rôles (section 3.4).
6. L'activation d'une phase ou d'un interrupteur (1B, 2, 3, sections médicales, documents, notes, arrivée autonome).
7. Toute décision automatisée ou tout nouveau calcul inféré à partir des renseignements (score, alerte, priorité).
8. Tout changement des messages envoyés (contenu, canal, fréquence).
9. Tout affaiblissement d'une mesure de la section 8 (chiffrement, journal, limite de débit, rétention).
10. Tout incident de confidentialité ou toute constatation d'un test d'intrusion de gravité élevée.
11. Tout changement de loi, de règlement ou de règle particulière (art. 97) applicable.

Les corrections sans effet sur les renseignements (affichage, performance) n'exigent qu'une ligne au journal des
versions ci-dessous.

### 12.3 Procédure

Chaque demande de changement du produit porte la mention « effet EFVP : oui/non » et, si oui, le numéro des sections
touchées. Le fournisseur publie une note de version « vie privée » avec chaque version qui a un effet. La clinique
dispose d'au moins 30 jours avant l'activation d'une fonction qui a un effet (les interrupteurs restent désactivés
par défaut).

### 12.4 Journal des versions de ce document

| Version | Date | Changement | Par |
|---|---|---|---|
| 1.0 | 2026-11-27 | Première version (phases 0 à 3) | Fournisseur |

---

## 13. Approbation et signatures

La loi ne nomme aucun signataire [V]. Par bonne pratique (guide CAI, par analogie), la plus haute autorité accepte les
conclusions et les risques résiduels. Pour une clinique, c'est la personne ayant la plus haute autorité, responsable
de la protection par défaut (art. 100), ou son délégué désigné par écrit. **Les signatures du fournisseur attestent
l'exactitude de la description technique; elles n'approuvent rien au nom de la clinique.**

### 13.1 Fournisseur — exactitude du volet produit

| Rôle | Nom | Signature | Date |
|---|---|---|---|
| Responsable technique | | | |
| Responsable de la protection des renseignements du fournisseur (P-39.1) | | | |

### 13.2 Clinique — adoption (à reprendre dans l'annexe clinique, section 12)

| Phase | Décision (approuvée / refusée / reportée) | Risques résiduels acceptés (ID) | Conditions | Nom, titre | Signature | Date |
|---|---|---|---|---|---|---|
| 0 — Existant | | | | | | |
| 1A — Accueil | | | | | | |
| 1B — Préparer ma visite | | | | | | |
| 2 — Mon dossier | | | | | | |
| 3 — Partage | | | | | | |

---

## Annexe A — Preuves techniques

Abréviations : `M/` = `aftercare-api/src/main/java/com/aftercare/aftercareapi/`, `R/` =
`aftercare-api/src/main/resources/`, `T/` = `aftercare-api/src/test/java/com/aftercare/aftercareapi/`,
`W/` = `fe-aftercare-web/src/`.

| Affirmation | Preuve |
|---|---|
| Schéma et colonnes (section 3.1) | `R/db/migration/postgresql/V1__baseline.sql`, `R/db/migration/common/V2__rbac.sql` à `V6__staff_ui_language_and_fr_texts.sql` |
| Chiffrement AES-256-GCM, IV 12 octets, préfixe `v1:`, AAD | `M/Services/PhiCrypto.java`; test `T/Services/PhiCryptoTests.java` |
| Masque du NAM `TREM •••• ••12` et validation de structure | `M/Services/HealthNumbers.java` (`mask`, `isValid`) |
| Rôles et permissions | `M/config/security/RolePermissions.java`, `M/config/security/AccessPolicy.java`; tests `T/security/AccessMatrix.java`, `T/security/AccessMatrixTests.java` |
| Rôles relus à chaque requête, désactivation immédiate | `M/config/security/StaffContextFilter.java` |
| Validation du jeton (émetteur, audience), CORS (en-têtes `Authorization`, `Content-Type`), chaîne publique sans JWT | `M/config/SecurityConfig.java`, `M/config/AudienceValidator.java` |
| Liens : 32 octets `SecureRandom`, SHA-256, code chiffré, révocation par réémission, 404 uniforme | `M/Services/AccessLinkService.java` |
| Contenu renvoyé à la page publique (questionnaire, rendez-vous) | `M/Services/PublicQuestionnaireService.java`, `M/controller/PublicQuestionnaireController.java` |
| Fil de messages complet et nom affiché du personnel renvoyé au porteur du lien (alors que le commentaire de classe dit « Exposes no names ») | `M/Services/PublicMessageService.java` (commentaire de classe, méthode `toDto`) |
| Limitation de débit 60/30/10 puis 1, en mémoire, IP de confiance | `M/config/RateLimitProperties.java`, `M/config/security/PublicRateLimitFilter.java`, `ClientIpResolver.java`, `TokenBucket.java`, `BucketMap.java`, `RateLimitStartupCheck.java` |
| Messages : variables permises, pied 911/811, libellés « suivi après votre intervention » | `M/Services/notifications/NotificationTemplates.java`, `NotificationRenderer.java`; test `T/Services/notifications/NotificationTemplatesTests.java` |
| Plafonds d'envoi (4 automatiques/jour/patient, 3 manuels/jour/cible, 300/h), heures calmes 21 h-8 h | `M/config/NotificationProperties.java` |
| Consentement vérifié à la mise en file et à l'envoi; remise à « inconnu » après changement | `M/Services/notifications/NotificationService.java`, `NotificationDispatcher.java`, `ContactPreferencesService.java`, `M/Services/PatientService.java` |
| SMTP avec STARTTLS par défaut; Twilio par HTTPS | `R/application.yml` (`SMTP_STARTTLS:true`), `M/Services/notifications/SmtpEmailSender.java`, `TwilioSmsSender.java` |
| Garde de configuration des fournisseurs réels | `M/config/NotificationConfigGuard.java` |
| Journal d'accès « ajout seul » applicatif (`@Immutable`), lecture ADMIN | `M/Models/AuditEvent.java`, `M/Repositories/AuditEventRepository.java`, `M/Services/AuditService.java`, `M/controller/AuditController.java` |
| Rétention : durées nulles par défaut, minimum 12 mois pour le journal, double verrou, simulation | `M/Services/jobs/RetentionService.java`, `RetentionJob.java`, `M/config/RetentionProperties.java`, `M/Services/ClinicSettingsService.java` (validation `auditMonths`), `R/application.yml` |
| Téléchargement de documents : `nosniff`, `no-store`, CSP `sandbox` | `M/controller/DocumentController.java`; reconnaissance du type : `M/Services/FileTypeSniffer.java` |
| Profil de développement : `/dev/token`, garde | `M/controller/DevTokenController.java`, `M/config/DevAuthGuard.java`, `M/config/DevAuthConfig.java`, `R/application-local.yml` (secrets de développement versionnés) |
| Graines de démonstration et liens fixes journalisés en profil `local` seulement | `M/config/LocalDataSeeder.java` |
| Base sans `sslmode` par défaut | `R/application.yml` (`DB_URL`) |
| Fichiers de profil de production vides | `R/application-prod.yml`, `application-staging.yml`, `application-qa.yml`, `application-dev.yml` |
| Twilio aux États-Unis; « héberger au Canada »; sauvegardes gardent les données purgées | `aftercare-api/README.md` (sections sécurité et notifications) |
| Liste blanche du jeton côté web | `W/app/auth.config.ts`, `W/app/auth/staff-auth.interceptor.ts` |
| Auth0 avec options par défaut (pas de `cacheLocation`, pas de jetons d'actualisation) | `W/app/auth/staff-auth.providers.ts` |
| `<meta name="referrer" content="no-referrer">` | `W/index.html` |
| Stockage du navigateur (langue seulement; identité factice en développement) | recherche de `localStorage`, `sessionStorage`, `document.cookie`, `indexedDB` dans `W/` |
| Copie du lien au presse-papiers | `W/app/shared/access-link/access-link.component.ts` |
| Configuration web sans secret | `W/environments/environment.ts` |
| Phases 1A à 3 (conception) | `aftercare-api/docs/specs/checkin-and-patient-access-spec.md` (sections 1-30) |
| Recherche (carte, NAM, droits d'accès) | `aftercare-api/docs/research/health-card-and-patient-access.md`, `front-desk-pain-points.md` |

Méthode : lecture du code les 2026-11-26 et 2026-11-27; aucun test d'intrusion, aucune exécution en production. Les
affirmations sur Auth0, l'hébergeur et les sous-traitants qui ne sont pas dans le code sont marquées « non
vérifiable ».

## Annexe B — Sources juridiques et niveau de vérification

| Source | Version | Niveau |
|---|---|---|
| LRSSS, RLRQ c. R-22.1 (art. 4, 6, 7, 10, 13, 14, 17-37, 45, 66, 67, 68, 77, 78, 92-110, 115-116, 159-163, 263, 265, Annexe II) | à jour au 15 octobre 2026 | Ouvert [V]; art. 73 non relu |
| R-22.1, r.1 (D. 947-2024) art. 10, 11-16 | à jour au 1er juillet 2026 | Ouvert [V] (art. 10 non relu au contre-contrôle) |
| R-22.1, r.2 (A.M. 2024-010) art. 1-8, 12-17, 19 | à jour au 1er juillet 2026 | Ouvert [V] |
| P-39.1 (art. 3, 3.1, 3.3, 17) | à jour au 15 octobre 2026 | Ouvert [V] |
| Loi sur l'assurance maladie A-29, art. 9.0.0.1 et 9.1 | légisQuébec | Ouvert [V] |
| Guide MSSS 24-522-03W (2025), s. 9.3.2 et 9.3.5 | 2025 | Ouvert [V] |
| CAI, *Guide d'accompagnement — EFVP* v3.1 (avril 2024) et modèle de rapport v1.1 | 2024 | Ouvert; **porte sur A-2.1 et P-39.1**, utilisé par analogie |
| CAI, rapport quinquennal 2026 | mai 2026 | Ouvert (copie locale) |
| Règle particulière sur la certification (2013) | 2013-06-20 | Ouvert (copie locale) |
| quebec.ca, certification des produits technologiques | mise à jour 2025-05-05 | Ouvert |
| Grille TGV `liste-criteres-TGV_v2026-04-24` | 2026-04-24 | Ouvert; cible de conception, pas une exigence |

Points **non tranchés** et marqués [I] : hébergement en région canadienne hors Québec = déclencheur art. 78;
certification non requise; version du fournisseur = « refonte »; utilisation par la clinique d'une évaluation art. 78
faite par le fournisseur.

## Annexe C — Hors portée

- Facturation RAMQ, vérification d'admissibilité, DSQ, Carnet santé, SAG, DMÉ : aucune intégration n'existe.
- La qualification du produit comme instrument médical (Santé Canada) : question distincte, ouverte.
- Le contenu clinique (questions, seuils d'alerte) : espace réservé jusqu'à validation [CL].
- Les renseignements que le fournisseur détient pour ses propres fins (clients, facturation) : P-39.1, EFVP du
  fournisseur distincte.
- Les postes de travail, réseaux et imprimantes de la clinique : couverts par l'annexe clinique (section 9) seulement.
- Lecture de carte par caméra, reconnaissance optique, borne, tablette partagée, affichage en salle d'attente :
  non construits (spécification §28); toute introduction exige une mise à jour (section 12).
- La recherche (communication à des chercheurs) : aucune fonction; exigerait une évaluation distincte.

## Annexe D — Mineurs et représentants (synthèse)

| Situation | Règle | Produit aujourd'hui | Produit prévu |
|---|---|---|---|
| Moins de 14 ans | Aucun droit d'accès personnel (art. 21); parent ou tuteur a l'accès (art. 23), sauf avis de la DPJ; consentement aux soins par le titulaire de l'autorité parentale (art. 6 al. 4, C.c.Q. art. 17) [V] | Le lien va à la coordonnée au dossier (souvent un parent) | Aucun compte (2); représentant `PARENT_UNDER_14` inscrit par un ADMIN (3), fin automatique à 14 ans |
| 14 à 17 ans | Consent seul à ses soins; un parent n'a accès qu'après consultation du mineur et avis de l'organisme (art. 24), certaines informations exclues (art. 24 al. 2) [V] | **Aucune protection** (R-41) | Pas d'auto-inscription; invitation par le comptoir seulement après décision [PO]; délégation par un mineur désactivée; accès parental seulement par un avis art. 24 consigné |
| Majeur inapte représenté | Tuteur ou mandataire : accès complet (art. 26) [V] | — | Représentant `TUTOR` / `MANDATARY` (3), pièce décrite, pas d'image |
| Majeur inapte non représenté | Conjoint, proche ou personne qui démontre un intérêt particulier qui consent aux soins : accès limité au nécessaire (art. 22, C.c.Q. art. 15) [V] | — | `CARE_CONSENT_ART_22`, portées choisies par un ADMIN (3) |
| Décès | Régime distinct (art. 27-31) [V] | — | Tout accès prend fin; demandes à la personne responsable |
| Délégation par un 14-17 ans dans le Carnet santé | Interdite selon la RAMQ [S] | — | Désactivée par défaut; décision [PO] |
