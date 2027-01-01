package tv.afnon.home;

import com.batoulapps.adhan.CalculationParameters;
import com.batoulapps.adhan.Madhab;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * French. Every interface string of {@link Text}, overridden; layout and fonts are English's. Settings → What's new,
 * the prayers have their Wolof names; surah names, radio stations and adhan voices keep their English or own names.
 */
final class TextFr extends Text {

    TextFr(boolean eastern) {
        super(false, eastern, false, "fr");
    }

    @Override
    Locale locale() {
        return Locale.FRANCE;
    }

    /** Countries by their English name; the rest keep it. */
    private static final Map<String, String> COUNTRIES = new HashMap<>();
    /** Cities whose French name differs from the English one. */
    private static final Map<String, String> CITIES = new HashMap<>();

    static {
        String[][] countries = {
            {"Senegal", "Sénégal"}, {"Egypt", "Égypte"}, {"Saudi Arabia", "Arabie saoudite"}, {"UAE", "Émirats arabes unis"},
            {"Kuwait", "Koweït"}, {"Jordan", "Jordanie"}, {"Lebanon", "Liban"}, {"Syria", "Syrie"}, {"Iraq", "Irak"},
            {"Bahrain", "Bahreïn"}, {"Yemen", "Yémen"}, {"Morocco", "Maroc"}, {"India", "Inde"}, {"Indonesia", "Indonésie"},
            {"Malaysia", "Malaisie"}, {"Singapore", "Singapour"}, {"Thailand", "Thaïlande"}, {"Japan", "Japon"},
            {"South Korea", "Corée du Sud"}, {"Turkey", "Turquie"}, {"United Kingdom", "Royaume-Uni"},
            {"Germany", "Allemagne"}, {"Netherlands", "Pays-Bas"}, {"Belgium", "Belgique"}, {"Austria", "Autriche"},
            {"Switzerland", "Suisse"}, {"Italy", "Italie"}, {"Spain", "Espagne"},
            {"Bosnia and Herzegovina", "Bosnie-Herzégovine"}, {"Denmark", "Danemark"}, {"United States", "États-Unis"},
            {"Nigeria", "Nigéria"}, {"South Africa", "Afrique du Sud"}, {"Australia", "Australie"},
            {"New Zealand", "Nouvelle-Zélande"},
        };
        for (String[] c : countries) COUNTRIES.put(c[0], c[1]);
        String[][] cities = {
            {"Cairo", "Le Caire"}, {"Alexandria", "Alexandrie"}, {"Makkah", "La Mecque"}, {"Madinah", "Médine"},
            {"Jerusalem", "Jérusalem"}, {"Damascus", "Damas"}, {"London", "Londres"}, {"Brussels", "Bruxelles"},
            {"Vienna", "Vienne"},
        };
        for (String[] c : cities) CITIES.put(c[0], c[1]);
    }

    @Override String cityOf(Prefs.City c) { String n = CITIES.get(c.en); return n != null ? n : c.en; }
    @Override String countryOf(Prefs.City c) { String n = COUNTRIES.get(c.countryEn); return n != null ? n : c.countryEn; }

    @Override String ref() { return d("An-Nisa 4:103"); }
    @Override String nextPrayer() { return "PROCHAINE PRIÈRE"; }
    @Override String today() { return "Prières du jour et Qibla"; }
    @Override String settings() { return "Réglages"; }
    @Override String fav() { return "FAVORIS"; }
    @Override String more() { return "AUTRES"; }
    @Override String all(int n) { return d("Applications\n" + n); }
    @Override String adhanAt() { return "Adhan à"; }
    @Override String nowTag() { return "EN COURS"; }
    @Override String nextTag() { return "À VENIR"; }
    @Override String jumuahLabel() { return "PRIÈRE DU VENDREDI"; }
    @Override String jumuah() { return "Àjjuma"; }
    @Override String kahf() { return "Sourate Al-Kahf aujourd'hui"; }
    @Override String kahfShort() { return "Al-Kahf"; }
    @Override String ramadanIn(int days) { return days == 1 ? "Ramadan demain" : d("Ramadan dans " + days + " jours"); }
    @Override String iftarIn() { return "IFTAR DANS"; }
    @Override String iftar() { return "Iftar"; }
    @Override String iftarTag() { return "IFTAR"; }
    @Override String suhoorTag() { return "IMSAK"; }
    @Override String suhoorTomorrow(String time) { return d("Suhoor demain jusqu'à " + time); }
    @Override String suhoorEnds(String time) { return d("Suhoor jusqu'à " + time); }
    @Override String comingSoon() { return "Cet écran arrive dans la prochaine mise à jour"; }
    @Override String hintApps() { return "▶  Applications"; }
    @Override String hintMore() { return "▼  Autres"; }
    @Override String hintFavs() { return "▲  Favoris"; }
    @Override String open(String app) { return "Ouvrir " + app; }
    @Override String network() { return "Réglages du réseau"; }
    @Override String inputs() { return "Sources"; }
    @Override String inputSwitch() { return "Choisir"; }
    @Override String inputChannels() { return "Chaînes TV"; }
    @Override String inputOn() { return "Branché"; }
    @Override String inputOff() { return "Non branché"; }
    @Override String inMinutes(long minutes, String hoursAndMinutes) { return minutes >= 60 ? in(hoursAndMinutes.replace(":", " h ")) : d("dans " + minutes + " min"); }
    @Override String apLabel() { return "LA PRIÈRE APPROCHE"; }
    @Override String apTitle(String prayer, long minutes, String hoursAndMinutes) { return minutes < 60 ? d(prayer + " dans " + minutes + (minutes == 1 ? " minute" : " minutes")) : prayer + " " + inMinutes(minutes, hoursAndMinutes); }
    @Override String apSub(CharSequence time) { return d("Adhan à " + time + " · Retour pour fermer"); }
    @Override String apOk() { return "D'accord"; }
    @Override String bannerSub(CharSequence time, int seconds) { return d("Adhan à " + time + " · disparaît dans " + seconds + " s"); }
    @Override String nowLabel() { return "C'EST L'HEURE DE"; }
    @Override String play() { return "Lancer l'adhan"; }
    @Override String stop() { return "Arrêter l'adhan"; }
    @Override String dismiss() { return "Fermer"; }
    @Override String radio() { return "Radio"; }
    @Override String stationRow() { return "Station"; }
    @Override String[] stationGroups() { return new String[] {"Radios du Coran", "Récitateurs"}; }
    @Override String radioPlay() { return "Écouter"; }
    @Override String radioStop() { return "Arrêter"; }
    @Override String screenOff() { return "Éteindre"; }
    @Override String radioNote() { return d("Continue sur l'accueil et l'économiseur d'écran · s'arrête quand une autre application joue du son"); }
    @Override String screenOffNote() { return d("Écran éteint, la radio continue · une touche pour revenir"); }
    @Override String hintClose() { return "Retour  Fermer"; }
    @Override String sectionRadio() { return "Radio"; }
    @Override String radioRowHelp(Radio.Station s) { return stationWhere(s) + " · demande internet"; }
    @Override String afterAdhanRow() { return "Après l'adhan"; }
    @Override String afterAdhanHelp() { return "La radio s'arrête pendant l'adhan, puis…"; }
    @Override String[] afterAdhanChoices() { return new String[] {"Reprend", "Reste arrêtée"}; }
    @Override String radioDarkRow() { return "Éteindre l'écran pendant l'écoute"; }
    @Override String radioDarkHelp() { return d("La radio continue · une touche rallume l'écran"); }
    @Override String[] radioDarkChoices() { return new String[] {"Économiseur", "+15 min", "Jamais"}; }
    @Override String nowHint(int minutes) { return minutes == 0 ? d("Retour pour fermer · se ferme seul après l'adhan") : d("Retour pour fermer · se ferme seul après " + minutes + " min"); }
    @Override String callCloseRow() { return "Fermer l'écran de l'adhan"; }
    @Override String callCloseHelp() { return "Puis retour à ce que vous regardiez"; }
    @Override String[] callCloseChoices() { return new String[] {"Après l'adhan", "1 min", "5 min", "10 min"}; }
    @Override String voiceRow() { return "Voix de l'adhan"; }
    @Override String voiceHelp() { return "Toutes les prières sauf Suba · s'écoute en parcourant la liste"; }
    @Override String fajrVoiceRow() { return "Adhan de Suba"; }
    @Override String fajrVoiceHelp() { return "De préférence avec « la prière est meilleure que le sommeil »"; }
    @Override String allTitle() { return "Toutes les applications"; }
    @Override String back() { return "Retour"; }
    @Override String chip(String prayer) { return prayer + " dans"; }
    @Override String favNote(int position) { return d("Favori · position " + position); }
    @Override String notFav() { return "Maintenir OK pour la mettre en favori"; }
    @Override String hintOpen() { return "OK  Ouvrir"; }
    @Override String hintHold() { return "Maintenir OK  Ranger ou désinstaller"; }
    @Override String moveEarlier() { return "Avancer dans les favoris"; }
    @Override String moveLater() { return "Reculer dans les favoris"; }
    @Override String putInPlaceOf(String app) { return "Mettre en favori à la place de " + app; }
    @Override String addFav() { return "Ajouter aux favoris"; }
    @Override String removeFav() { return "Retirer des favoris"; }
    @Override String uninstall() { return "Désinstaller"; }
    @Override String cancel() { return "Annuler"; }
    @Override String favourite() { return "Favori"; }
    @Override String dayTitle() { return "Prières du jour"; }
    @Override String home() { return "Accueil"; }
    @Override String school(Madhab m) { return m == Madhab.HANAFI ? "Tàkkusaan : hanafite" : "Tàkkusaan : majorité (chaféite, malikite)"; }
    @Override String sectionPrayer() { return "Heures de prière"; }
    @Override String sectionAdjust() { return "Ajuster les heures"; }
    @Override String adjustTimeHelp(String time, boolean tomorrow) { return d((tomorrow ? "Demain " : "Aujourd'hui ") + time + " · en minutes, jusqu'à 30 plus tôt ou plus tard"); }
    @Override String sectionReminders() { return "Rappels et adhan"; }
    @Override String sectionDisplay() { return "Image et affichage"; }
    @Override String sectionNetwork(String ssid) { return ssid == null ? "Réseau" : "Réseau · " + ssid; }
    @Override String sectionDevice() { return "Réglages de la télé"; }
    @Override String sectionNews() { return "Nouveautés"; }
    @Override String newsVersion(String version) { return "Afnon " + version(version); }
    @Override String preview() { return "Tàkkusaan aujourd'hui avec ces réglages"; }
    @Override String location() { return "Ville"; }
    @Override String country() { return "Pays"; }
    @Override String region() { return "Région"; }
    @Override String[] regions() { return new String[] {"Monde arabe", "Asie", "Europe", "Amériques", "Afrique", "Océanie"}; }
    @Override String locationHelp(double lat, double lng) { return d(String.format(Locale.US, "%.2f° %s · %.2f° %s", Math.abs(lat), lat >= 0 ? "N" : "S", Math.abs(lng), lng >= 0 ? "E" : "O") + " · à choisir dans la liste"); }
    @Override String place(String city, String country) { return city + ", " + country; }
    @Override String method() { return "Méthode de calcul"; }
    @Override String asrSchool() { return "École pour Tàkkusaan"; }
    @Override String asrSchoolHelp() { return "Change seulement l'heure de Tàkkusaan"; }
    @Override String[] asrSchools() { return new String[] {"Majorité", "Hanafite"}; }
    @Override String hijriAdjust() { return "Ajuster la date hégirienne"; }
    @Override String hijriToday(String date) { return "Aujourd'hui : " + date; }
    @Override String days(int n) { return d((n > 0 ? "+" : "") + n + (Math.abs(n) < 2 ? " jour" : " jours")); }
    @Override String roomHelp() { return "Pour montrer la Qibla depuis votre place"; }
    @Override String notSet() { return "Non réglé"; }
    @Override String remind() { return "Rappel avant la prière"; }
    @Override String remindHelp() { return "Sur l'accueil et par-dessus les vidéos"; }
    @Override String[] remindChoices() { return new String[] {"5 min", "10 min", "15 min", "20 min", "30 min", "Non"}; }
    @Override String remindVoiceRow() { return "Rappel parlé"; }
    @Override String remindVoiceHelp() { return "Dit «اقترب موعد صلاة …» avec le rappel"; }
    @Override String announceRow() { return "Annoncer l'heure"; }
    @Override String announceHelp() { return "Dit «حان الآن موعد صلاة …» quand l'adhan de la prière est coupé"; }
    @Override String adhanRow() { return "Adhan"; }
    @Override String adhanHelp() { return "Se lance à l'heure · peut être coupé pour chaque prière"; }
    @Override String language() { return "Langue"; }
    @Override String languageHelp() { return "« Télé » suit la langue de la télé"; }
    @Override String[] languages() { return new String[] {"Télé", "العربية", "English", "Indonesia", "Français"}; }
    @Override String digits() { return "Chiffres"; }
    @Override String clockRow() { return "Heure"; }
    @Override String clockHelp() { return "« Télé » suit le réglage de la télé"; }
    @Override String[] clocks() { return new String[] {"Télé", "12 h", "24 h"}; }
    @Override String themeRow() { return "Couleurs"; }
    @Override String themeHelp() { return "Pour les réglages et les autres écrans"; }
    @Override String[] themes() { return new String[] {"Lapis", "Émeraude", "Émeraude foncé", "Turquoise", "Bordeaux", "Prune", "Noir kiswa"}; }
    @Override String nightRow() { return "Mode nuit"; }
    @Override String nightHelp() { return "Des couleurs plus douces pour le soir"; }
    @Override String nightOn() { return "Activer le mode nuit"; }
    @Override String nightOff() { return "Couper le mode nuit"; }
    @Override String saverRow() { return "Économiseur d'écran"; }
    @Override String[] savers() { return new String[] {"Prochaine prière", "Coran, dans l'ordre", "Coran, ordre de la révélation", "Verset du jour", "Mes photos"}; }
    @Override String saverPrayerHelp() { return "L'heure, la date et la prochaine prière"; }
    @Override String saverVerseHelp(int surah, int ayah) { return "Reprend à " + verseRef(surah, ayah); }
    @Override String saverDayHelp() { return "Un verset toute la journée, le suivant demain"; }
    @Override String saverStart() { return "Commencer à"; }
    @Override String saverResume(int surah, int ayah) { return "Reprendre à " + verseRef(surah, ayah); }
    @Override String saverTimeRow() { return "Heure et prochaine prière sous le verset"; }
    @Override String saverTimeHelp() { return "Si non, le verset seul"; }
    @Override String favIconsRow() { return "Favoris sans leur nom"; }
    @Override String favIconsHelp() { return "Seules les icônes restent sur l'accueil"; }
    @Override String networkRow() { return "Réglages du réseau de la télé"; }
    @Override String networkHelp() { return "Wi-Fi et câble"; }
    @Override String deviceRow() { return "Réglages de la télé"; }
    @Override String deviceHelp() { return "Image, son, applications et système"; }
    @Override String healthRow() { return "Arrêts et redémarrages"; }
    @Override String healthHelp() { return "Quand Afnon s'est fermée, et pourquoi"; }
    @Override String healthNone() { return "Rien pour l'instant"; }
    @Override String tvStarted() { return "la télé a démarré"; }
    @Override String offAfterHome() { return "écran éteint juste après Accueil"; }
    @Override String closed(int reason, int status) {
        switch (reason) {
            case 3: return "mémoire pleine";
            case 4: case 5: return "erreur";
            case 6: return "bloquée";
            case 9: return "trop gourmande";
            case 10: case 11: return "fermée par quelqu'un";
            case 16: return "mise à jour";
            default: return "arrêtée (" + reason + "/" + status + ")";
        }
    }
    @Override String updateRow() { return "Mise à jour d'Afnon"; }
    @Override String hintMove() { return "▲▼  Se déplacer"; }
    @Override String hintChange() { return "◀▶  Changer"; }
    @Override String hintChoose() { return "OK  Choisir"; }
    @Override String hintBackMenu() { return "Retour  Menu"; }
    @Override String hintEdit() { return "OK  Modifier"; }
    @Override String hintSwitch() { return "OK  Oui/Non"; }
    @Override String hintSave() { return "OK  Enregistrer"; }
    @Override String hintBackCancel() { return "Retour  Annuler"; }
    @Override String saved() { return "✓  Enregistré"; }
    @Override String qibla() { return "QIBLA"; }
    @Override String north() { return "▲ Nord"; }
    @Override String qiblaHint() { return "Alignez le nord de la boussole avec le vrai nord"; }
    @Override String bellToggle() { return "Adhan oui/non pour cette prière"; }
    @Override String hintBackHome() { return "Retour  Accueil"; }
    @Override String bell(boolean on) { return on ? "Adhan activé" : "Adhan coupé"; }
    @Override String rowNow() { return "en cours"; }
    @Override String passed(boolean sunrise) { return "passé"; }
    @Override String in(String duration) { return d("dans " + duration); }
    @Override String qiblaDirection(double bearing) { return octant(bearing) + " · depuis " + city(); }
    @Override String octant(double bearing) { return new String[] {"Nord", "Nord-est", "Est", "Sud-est", "Sud", "Sud-ouest", "Ouest", "Nord-ouest"}[sector(bearing)]; }
    @Override String qiblaRelative(double clockwise) { return "La Qibla est " + new String[] {"devant vous", "devant, à droite", "à votre droite", "derrière, à droite", "derrière vous", "derrière, à gauche", "à votre gauche", "devant, à gauche"}[sector(clockwise)]; }
    @Override String facingLine(int facing) { return "Vous regardez vers : " + bearingLabel(facing); }
    @Override String tvMarker() { return "▲ Télé"; }
    @Override String roomButton(boolean set) { return set ? "Changer l'orientation" : "Régler l'orientation"; }
    @Override String roomTitle() { return "Orientation de la pièce"; }
    @Override String roomTip() { return "Mettez-vous face à la télé, ouvrez la boussole du téléphone et tenez-le à plat devant vous, puis réglez ici le nombre affiché. Une seule fois suffit tant que la télé ne bouge pas."; }
    @Override String roomKeys() { return "◀ ▶  5°     ▲ ▼  45°     OK  Enregistrer     Retour  Annuler"; }
    @Override String hintQibla() { return "▶  Qibla"; }
    @Override String hintTimes() { return "◀  Heures"; }
    @Override String[] prayerNames() { return new String[] {"Suba", "Lever", "Tisbaar", "Tàkkusaan", "Timis", "Gee"}; }
    @Override String[] hijriMonths() { return new String[] {"Mouharram", "Safar", "Rabi al-awwal", "Rabi al-thani", "Joumada al-oula", "Joumada al-thania", "Rajab", "Chaabane", "Ramadan", "Chawwal", "Dhou al-qi'da", "Dhou al-hijja"}; }
    @Override String hijriSuffix() { return " H"; }
    @Override String photos() { return "Mes photos"; }
    @Override String photosTip() { return "Avec l'appareil photo de votre téléphone, visez ce code. Une page s'ouvre : choisissez vos photos, elles arrivent sur la télé."; }
    @Override String photosWifi() { return "Le téléphone doit être sur le même Wi-Fi que la télé."; }
    @Override String photosNoNetwork() { return "La télé n'est pas connectée au Wi-Fi."; }
    @Override String photosCount(int n) { return n == 0 ? "Aucune photo à vous pour l'instant" : d(n + (n == 1 ? " photo sur la télé" : " photos sur la télé")); }
    @Override String photosWebRow() { return "Photos d'internet"; }
    @Override String photosWebHelp() { return "La télé cherche chaque jour de nouveaux paysages gratuits"; }
    @Override String overHomeRow() { return "Toujours ouvrir sur Afnon Photos"; }
    @Override String overHomeHelp() { return "À la place de l'accueil d'origine de la télé"; }
    @Override String chaseRow() { return "Le chat et la souris"; }
    @Override String chaseHelp() { return "Ils se courent après de temps en temps sur l'accueil"; }
    @Override String soundsRow() { return "Sons de la télécommande"; }
    @Override String soundsHelp() { return "Un petit son quand on change d'icône et sur OK"; }
    @Override String photosMoveRow() { return "Photos en mouvement"; }
    @Override String photosMoveHelp() { return "Un mouvement lent, comme une caméra · à couper si la télé ralentit"; }
    @Override String saverPhotosHelp() { return "Vos photos, avec une grande horloge et la prochaine prière"; }

    @Override String stationWhere(Radio.Station s) {
        if (s.reciter) return d("Récitation 24 h/24");
        switch (s.id) {
            case "cairo": return d("Le Caire · 98.2 FM");
            case "jordan": return "Jordanie";
            case "ksa_quran":
            case "ksa_nida": return "Arabie saoudite";
            default: return super.stationWhere(s);
        }
    }

    @Override String radioStatus(int s) {
        switch (s) {
            case Radio.PLAYING: return "En direct";
            case Radio.CONNECTING: return "Connexion…";
            case Radio.RETRYING: return "Signal perdu · nouvel essai";
            case Radio.PAUSED: return "En pause pour l'adhan";
            default: return "Arrêtée";
        }
    }

    @Override String methodName(Method m) {
        switch (m.id) {
            case "UMM_AL_QURA": return "Umm al-Qura, La Mecque";
            case "MUSLIM_WORLD_LEAGUE": return "Ligue islamique mondiale";
            case "KARACHI": return "Université des sciences islamiques, Karachi";
            case "DUBAI": return "Dubai";
            case "KUWAIT": return "Koweït";
            case "QATAR": return "Qatar";
            case "NORTH_AMERICA": return "ISNA, Amérique du Nord";
            case "MOON_SIGHTING_COMMITTEE": return "Moonsighting Committee";
            case "SINGAPORE": return "Singapour";
            case "OMAN_AWQAF": return "Ministère des Awqaf, Oman";
            case "MOROCCO_HABOUS": return "Ministère des Habous, Maroc";
            default: return "Autorité générale égyptienne";
        }
    }

    @Override String methodAngles(Method m) {
        CalculationParameters p = m.parameters();
        String fajr = "Angle Suba " + trim(p.fajrAngle) + "°";
        String isha = p.ishaInterval > 0
            ? "Gee " + p.ishaInterval + " min après Timis" + (m == Method.UMM_AL_QURA ? " (120 pendant le Ramadan)" : "")
            : "Gee " + trim(p.ishaAngle) + "°";
        int[] add = m.dayAdjustments();
        int plus = add[0];
        String some = "";
        for (int i = 0; i < 3; i++) if (add[i] != 0) some += " · " + prayerNames()[PrayerDay.DHUHR + i] + " +" + add[i] + " min";
        String extra = m == Method.MOROCCO_HABOUS
            ? " · Tisbaar +5 min · horizon de chaque ville"
            : plus != add[1] || plus != add[2] || plus == 0 ? some : " · Tisbaar, Tàkkusaan et Timis +" + plus + " min";
        return d(fajr + " · " + isha + extra);
    }

    private static String trim(double v) {
        return v == Math.rint(v) ? String.valueOf((int) v) : String.valueOf(v);
    }

    private static int sector(double degrees) {
        return (int) Math.round(((degrees % 360) + 360) % 360 / 45) % 8;
    }

    @Override String updateHelp(int state, int failure, String current, String latest) {
        String now = version(current);
        switch (state) {
            case Updates.LATEST: return "Version " + now + " : la plus récente";
            case Updates.AVAILABLE: return "Version " + now + sep() + "version " + version(latest) + " disponible";
            case Updates.DOWNLOADING:
            case Updates.INSTALLING: return "Afnon revient tout seul après l'installation";
            case Updates.NOT_ALLOWED: return "Autorisez Afnon à installer des applications dans les réglages de la télé";
            case Updates.FAILED:
                if (failure == Updates.OFFLINE) return "Mise à jour introuvable ; vérifiez internet";
                if (failure == Updates.DOWNLOAD) return "Le téléchargement s'est arrêté";
                return "La télé a refusé la mise à jour";
            default: return "Version " + now + sep() + "OK pour chercher une mise à jour";
        }
    }

    @Override String updateValue(int state, int percent, String latest) {
        switch (state) {
            case Updates.CHECKING: return "Recherche…";
            case Updates.LATEST: return "À jour";
            case Updates.AVAILABLE: return "Installer " + version(latest);
            case Updates.DOWNLOADING: return d("Téléchargement " + percent) + (eastern ? "٪" : "%");
            case Updates.INSTALLING: return "Installation…";
            case Updates.FAILED:
            case Updates.NOT_ALLOWED: return "Réessayer";
            default: return "Vérifier";
        }
    }

}
