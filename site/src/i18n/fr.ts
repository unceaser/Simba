import type { Dict } from './en';

// Vouvoiement, comme dans l’appli ; les termes viennent des chaînes de l’appli (values-fr).
// Les espaces avant : ; ! ? % et à l’intérieur des « » sont rendues insécables par typeset().
const fr: Dict = {
  short: 'FR',
  meta: {
    title: 'Simba Reader — Lire des EPUB, PDF et mangas sur Android',
    description:
      'Lisez vos livres EPUB, FB2, MOBI et PDF gratuitement et sans publicité sur Android. Téléchargez des mangas à lire hors ligne et suivez votre temps de lecture.',
    ogAlt: 'Simba sur deux téléphones : la bibliothèque et une page de livre',
  },
  nav: {
    skip: 'Aller au contenu',
    reading: 'Lecture',
    library: 'Bibliothèque',
    manga: 'Mangas',
    stats: 'Statistiques',
    themes: 'Thèmes',
    download: 'Télécharger',
    menu: 'Menu',
    close: 'Fermer',
    language: 'Langue',
    theme: { auto: 'Thème : comme sur l’appareil', light: 'Thème : clair', dark: 'Thème : sombre' },
  },
  a11y: { glance: 'Simba en bref', screenshot: 'Capture d’écran' },
  hero: {
    eyebrow: 'Gratuit · Android 8.0+',
    lead: 'Une liseuse douillette pour livres, documents et mangas',
    text: 'Ouvrez vos livres dans tous les formats courants et lisez des mangas en ligne ou hors ligne. Simba reprend là où vous en étiez, garde vos citations préférées et vous montre combien vous lisez.',
    cta: 'Télécharger l’APK',
    github: 'Code source sur GitHub',
    meta: ['Sans publicité', 'Sans compte', '6 langues'],
    altLibrary: 'La bibliothèque de Simba avec une carte pour reprendre la lecture, le temps de lecture hebdomadaire, les citations et les filtres',
    altCurl: 'Une page du « Comte de Monte-Cristo » qui se courbe sous le doigt',
  },
  highlights: [
    { value: '11', label: 'formats', text: 'EPUB, FB2, MOBI, PDF, DOCX, CBZ et d’autres' },
    { value: '6', label: 'façons de tourner la page', text: 'De la page qui se courbe comme du papier au défilement continu' },
    { value: '32', label: 'thèmes de lecture', text: 'Et vos propres couleurs et polices' },
    { value: '6', label: 'langues', text: 'Anglais, ukrainien, allemand, espagnol, italien, français' },
  ],
  reading: {
    kicker: 'Livres',
    title: 'Comme un vrai livre',
    text: 'Simba compose elle-même chaque page : pagination précise, césure selon la langue, texte justifié, épigraphes, poèmes et images. Chaque livre se rouvre exactement là où vous l’avez laissé, au pixel près.',
    features: [
      { icon: 'curl', title: 'Page qui se courbe', text: 'La page suit votre doigt comme du papier. Ou choisissez le glissement, le recouvrement, le fondu, le changement instantané ou le défilement continu.' },
      { icon: 'font', title: 'Vos polices', text: 'Literata, Noto Serif, Roboto et d’autres polices du système, plus vos propres TTF/OTF — ajoutez toute une famille d’un coup.' },
      { icon: 'quote', title: 'Citations', text: 'Sélectionnez du texte sur plusieurs pages, enregistrez des citations et revenez à la page d’où vous veniez.' },
      { icon: 'moon', title: 'Minuteur de sommeil', text: 'Ne touchez plus l’écran : il s’assombrit doucement et le téléphone se verrouille.' },
    ],
    demoTitle: 'Essayez les thèmes de lecture',
    demoHint: 'Touchez la page pour la tourner',
    altLook: 'Couleurs des pages dans le panneau Affichage',
    altPaper: 'Une page du « Comte de Monte-Cristo » avec le thème Papier',
    altCrimson: 'La même page avec le thème Cramoisi',
    altFont: 'Le panneau Affichage : police de caractères, taille du texte, espacement des lettres et texte en gras',
    altControls: 'Le panneau inférieur de la liseuse : un curseur de progression et des boutons rapides',
  },
  library: {
    kicker: 'Bibliothèque',
    title: 'Deux étagères, une bibliothèque',
    text: 'Les livres et les mangas ont chacun leur étagère, avec leurs propres filtres, leurs statistiques et leur carte « Reprendre la lecture ». Regroupez une étagère par auteurs, genres, séries et formats, comme une appli musicale regroupe les albums.',
    features: [
      { icon: 'folder', title: 'Tout un dossier d’un coup', text: 'Choisissez des fichiers ou ajoutez un dossier avec tous ses sous-dossiers. Les doublons sont ignorés.' },
      { icon: 'list', title: 'Listes de lecture', text: 'Créez vos collections ou laissez le catalogue malin regrouper vos livres par auteur, genre et série.' },
      { icon: 'tag', title: 'Genres et séries', text: 'Lus dans les métadonnées EPUB et FB2, ou définis par vous depuis le menu du livre.' },
      { icon: 'pages', title: 'PDF et BD', text: 'Page par page ou en défilement vertical, avec zoom à deux doigts et mode nuit.' },
    ],
    formatsTitle: 'Ouvre',
    formats: ['EPUB', 'FB2', 'FB2.ZIP', 'MOBI', 'AZW', 'PRC', 'PDF', 'DOCX', 'ODT', 'RTF', 'TXT', 'HTML', 'CBZ'],
    altGrid: 'L’étagère des livres : couvertures avec la progression et filtres par statut',
    altLists: 'Listes de lecture avec progression : « Nuits gothiques », « Classiques ukrainiens », « À lire cet hiver »',
    altQuotes: 'Citations enregistrées de plusieurs livres',
  },
  manga: {
    kicker: 'Mangas et manhwas',
    title: 'Les mêmes extensions que Mihon',
    text: 'Simba intègre une partie du moteur de Mihon : l’API des sources, la couche réseau et le chargeur d’extensions. Ajoutez un dépôt d’extensions par son lien, installez des sources et lisez en ligne ou hors ligne.',
    note: 'Simba n’inclut aucun dépôt : c’est vous qui choisissez lesquels ajouter.',
    features: [
      { icon: 'book-open', title: 'Modes de lecture', text: 'Bande webtoon, de droite à gauche, de gauche à droite et pages verticales, avec des chapitres sans coupure en mode webtoon. Touchez deux fois la zone à agrandir. Vous pouvez désactiver le changement de page au toucher.' },
      { icon: 'sparkle', title: 'Catalogue malin', text: 'Une touche et Simba range vos mangas en collections et leur donne un nom.' },
      { icon: 'download', title: 'Téléchargements en arrière-plan', text: 'Les chapitres continuent de se télécharger après la fermeture de l’appli et reprennent là où ils s’étaient arrêtés.' },
      { icon: 'sync', title: 'Sauvegardes dans les deux sens', text: 'Une sauvegarde complète .simba ou une .tachibk pour Mihon. Restaurez depuis l’une ou l’autre.' },
    ],
    credit: 'BD des captures d’écran : Pepper&Carrot (traduit par la communauté) et Mini Fantasy Theater de David Revoy (CC BY 4.0) ; Little Nemo in Slumberland et Hokusai Manga (domaine public).',
    altLibrary: 'L’étagère des mangas avec une carte pour reprendre Pepper&Carrot',
    altDetails: 'La page de Pepper&Carrot : description, genres et liste des chapitres',
    altReader: 'Un épisode de Pepper&Carrot dans la liseuse de mangas',
  },
  stats: {
    kicker: 'Statistiques',
    title: 'Statistiques de lecture des livres et mangas',
    text: 'Graphiques par semaine, par mois et par an, les heures où vous lisez le plus, un calendrier de lecture et les jours d’affilée — séparément pour les livres et les mangas. Recherchez vos sessions par titre et filtrez-les par période et par durée.',
    cards: [
      { value: '3 h 52 min', label: 'cette semaine' },
      { value: '+18 %', label: 'par rapport à la semaine dernière' },
      { value: '18', label: 'jours d’affilée' },
      { value: '260', label: 'pages tournées' },
    ],
    calendar: 'Calendrier de lecture',
    less: 'Moins',
    more: 'Plus',
    alt: 'Statistiques de lecture : temps de la semaine, sessions, session moyenne, pages et jours d’affilée',
  },
  themes: {
    kicker: 'À votre goût',
    title: '15 palettes pour le jour et la nuit',
    text: 'Choisissez une palette inspirée des couleurs Pantone. Essayez-la en mode clair et sombre sur cette page et dans l’aperçu de la bibliothèque. Vous pouvez choisir une autre couleur pour l’icône de l’application.',
    modes: { auto: 'Comme le système', light: 'Clair', dark: 'Sombre' },
    names: {
      matcha: 'Matcha', emerald: 'Émeraude', lagoon: 'Lagon',
      blue: 'Saphir', peri: 'Pervenche', amethyst: 'Améthyste',
      orchid: 'Orchidée', quartz: 'Quartz', cabernet: 'Cabernet',
      tangerine: 'Mandarine', amber: 'Ambre', sun: 'Soleil',
      mocha: 'Moka', graphite: 'Graphite', amoled: 'AMOLED',
    },
    alt: 'La bibliothèque avec la palette {name}',
  },
  cats: {
    kicker: 'Fait avec amour',
    title: 'Trois chats bien vivants',
    text: 'Ils clignent des yeux, remuent les oreilles et miaulent quand vous les touchez. Simba vit dans l’appli ; les deux autres sont ses amis.',
    meow: 'Miaou !',
    hint: 'Touchez les chats 🐾',
    simba: 'Simba',
    friends: 'Les amis de Simba',
    labels: { simba: 'Le chat Simba. Touchez pour jouer', ragdoll: 'Chat ragdoll Y. Pylypchuk. Touchez pour jouer', black: 'Chat noir Derves. Touchez pour jouer' },
    alt: 'L’écran À propos avec Simba et ses amis',
  },
  download: {
    title: 'Obtenir Simba',
    text: 'Gratuit. Sans publicité. Sans compte. Android 8.0 ou plus récent.',
    button: 'Télécharger Simba {v}',
    released: 'publiée le {date}',
    steps: [
      { title: 'Téléchargez l’APK', text: 'Le fichier pèse environ {size}.' },
      { title: 'Ouvrez-le sur votre téléphone', text: 'Si Android le demande, autorisez l’installation depuis cette source.' },
      { title: 'C’est tout', text: 'Simba vérifie elle-même les mises à jour et les installe en quelques touches.' },
    ],
    qr: 'Scannez pour la télécharger sur votre téléphone',
    all: 'Toutes les versions',
    notes: 'Nouveautés',
  },
  faq: {
    title: 'Questions',
    items: [
      { q: 'Simba est-elle gratuite ?', a: 'Oui. Téléchargez-la gratuitement depuis GitHub Releases. Pas de publicité, pas de compte. Son code est ouvert, sous licence GPL-3.0.' },
      { q: 'D’où viennent les mangas ?', a: 'Des dépôts d’extensions que vous ajoutez vous-même — les mêmes que ceux de Mihon. Simba n’héberge aucun contenu et n’inclut aucun dépôt.' },
      { q: 'Puis-je reprendre ma bibliothèque de Mihon ?', a: 'Oui. Restaurez une sauvegarde .tachibk de Mihon ou de Tachiyomi : Simba récupère votre bibliothèque, les chapitres lus, les dernières pages, l’historique de lecture et les dépôts, puis propose d’installer les extensions manquantes en une touche.' },
      { q: 'Une mise à jour garde-t-elle mes livres ?', a: 'Oui. Simba cherche les nouvelles versions au lancement et une fois par jour, vérifie que l’APK est bien celui de Simba, signé avec la même clé, et le confie à l’installateur d’Android. Vos livres, mangas et réglages restent en place.' },
      { q: 'Le catalogue ne se charge pas. Que faire ?', a: 'Certaines ROM bloquent l’accès au réseau des applis récemment installées. Ouvrez Paramètres → Applications → Simba → Données mobiles et Wi-Fi et autorisez l’accès au réseau.' },
    ],
  },
  footer: {
    tagline: 'Une liseuse douillette pour livres, documents et mangas',
    links: { github: 'GitHub', releases: 'Versions', readme: 'Lisez-moi' },
    license: 'Simba est un logiciel libre, sous licence {link} ou ultérieure.',
    credits:
      'Simba utilise une partie du moteur de Mihon / Tachiyomi (Apache License 2.0). La police Literata est distribuée sous SIL Open Font License 1.1. Simba n’est affiliée ni à Mihon, ni à Tachiyomi, ni à aucun dépôt d’extensions, et n’héberge aucun contenu.',
    demo:
      'Contenu de démonstration des captures : livres du domaine public issus de Standard Ebooks et de Wikisource ; Pepper&Carrot (traduit par la communauté) et Mini Fantasy Theater de David Revoy, CC BY 4.0 ; Little Nemo in Slumberland et Hokusai Manga, domaine public, via Wikimedia Commons.',
    made: 'Développé par Y. Pylypchuk et Derves',
  },
  demo: {
    // Chapitre I de l’édition Calmann-Lévy de 1889, d’après Wikisource
    author: 'Alexandre Dumas',
    title: 'Le Comte de Monte-Cristo',
    chapter: 'Chapitre I',
    paragraphs: [
      'Le 24 février 1815, la vigie de Notre-Dame de la Garde signala le trois-mâts le Pharaon, venant de Smyrne, Trieste et Naples.',
      'Comme d’habitude, un pilote côtier partit aussitôt du port, rasa le château d’If, et alla aborder le navire entre le cap de Morgion et l’île de Rion.',
      'Aussitôt, comme d’habitude encore, la plate-forme du fort Saint-Jean s’était couverte de curieux ; car c’est toujours une grande affaire à Marseille que l’arrivée d’un bâtiment, surtout quand ce bâtiment, comme le Pharaon, a été construit, gréé, arrimé sur les chantiers de la vieille Phocée, et appartient à un armateur de la ville.',
      'Cependant ce bâtiment s’avançait ; il avait heureusement franchi le détroit que quelque secousse volcanique a creusé entre l’île de Calasareigne et l’île de Jaros ; il avait doublé Pomègue, et il s’avançait sous ses trois huniers, son grand foc et sa brigantine, mais si lentement et d’une allure si triste, que les curieux, avec cet instinct qui pressent un malheur, se demandaient quel accident pouvait être arrivé à bord. Néanmoins les experts en navigation reconnaissaient que si un accident était arrivé, ce ne pouvait être au bâtiment lui-même ; car il s’avançait dans toutes les conditions d’un navire parfaitement gouverné : son ancre était en mouillage, ses haubans de beaupré décrochés ; et près du pilote, qui s’apprêtait à diriger le Pharaon par l’étroite entrée du port de Marseille, était un jeune homme au geste rapide et à l’œil actif, qui surveillait chaque mouvement du navire et répétait chaque ordre du pilote.',
      'La vague inquiétude qui planait sur la foule avait particulièrement atteint un des spectateurs de l’esplanade de Saint-Jean, de sorte qu’il ne put attendre l’entrée du bâtiment dans le port ; il sauta dans une petite barque et ordonna de ramer au-devant du Pharaon, qu’il atteignit en face de l’anse de la Réserve.',
      'En voyant venir cet homme, le jeune marin quitta son poste à côté du pilote, et vint, le chapeau à la main, s’appuyer à la muraille du bâtiment.',
      'C’était un jeune homme de dix-huit à vingt ans, grand, svelte, avec de beaux yeux noirs et des cheveux d’ébène ; il y avait dans toute sa personne cet air calme et de résolution particulier aux hommes habitués depuis leur enfance à lutter avec le danger.',
      '— Ah ! c’est vous, Dantès ! cria l’homme à la barque ; qu’est-il donc arrivé, et pourquoi cet air de tristesse répandu sur tout votre bord ?',
      '— Un grand malheur, monsieur Morrel ! répondit le jeune homme, un grand malheur, pour moi surtout : à la hauteur de Civita-Vecchia, nous avons perdu ce brave capitaine Leclère.',
      '— Et le chargement ? demanda vivement l’armateur.',
    ],
    page: 'Page {n} sur {total}',
    prev: 'Page précédente',
    next: 'Page suivante',
    themeLabel: 'Thème de lecture',
    book: 'livre',
    themes: { day: 'Jour', paper: 'Papier', sepia: 'Sépia', rose: 'Rose', mint: 'Menthe', sky: 'Ciel', dusk: 'Crépuscule', night: 'Nuit', crimson: 'Cramoisi', amoled: 'AMOLED' },
  },
  date: 'fr-FR',
  ogLocale: 'fr_FR',
};

/** French spacing: a no-break space before : ; ! ? % » and after «, so they never start a line. */
function typeset<T>(v: T): T {
  if (typeof v === 'string') return v.replace(/ ([:;!?%»])/g, ' $1').replace(/« /g, '« ') as T;
  if (Array.isArray(v)) return v.map(typeset) as T;
  if (v && typeof v === 'object') return Object.fromEntries(Object.entries(v).map(([k, x]) => [k, typeset(x)])) as T;
  return v;
}

export default typeset(fr);
