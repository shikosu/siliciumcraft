package eu.teovidal.siliciumcraft.datagen;

import java.util.List;
import java.util.stream.Stream;

/** Textes du banc de défis : le bloc, les énoncés et l'écran. */
final class ChallengeTexts {

    /**
     * Un texte. « ~ » y tient la place d'une espace insécable, comme en TeX : Minecraft coupe une ligne à chaque espace
     * ordinaire, même dans « A + B » ou « 12 V ». En français, la ponctuation double en reçoit une d'office.
     *
     * @param key clé de traduction complète
     */
    record Text(String key, String english, String french) {

        private static final char NO_BREAK_SPACE = '\u00A0';

        Text {
            english = english.replace('~', NO_BREAK_SPACE);
            french = french.replaceAll(" (?=[:;!?»])|(?<=«) ", "~").replace('~', NO_BREAK_SPACE);
        }
    }

    /** Énoncés : ils disent tout ce que le banc vérifie, sauf les ports, que l'écran écrit d'après le code. */
    private static final List<Text> GOALS = List.of(
            name("loaded_divider", "Voltage Divider", "Pont diviseur"),
            goal("loaded_divider",
                    "Make 2.5~V out of the 5~V supply, within~5~%%, while the load draws from 0 to 0.5~mA. Two resistors are enough, if they are well chosen.",
                    "Tirez 2,5~V de l'alimentation 5~V, à~5~%%~près, pendant que la charge prend de 0 à 0,5~mA. Deux résistances suffisent, si elles sont bien choisies."),
            name("full_adder", "Full Adder", "Additionneur 1 bit"),
            goal("full_adder",
                    "Add three bits. S is the units bit of the sum, COUT is the carry: 1~+~1~+~0 gives S~=~0 and COUT~=~1.",
                    "Additionnez trois bits. S est le bit des unités de la somme, COUT la retenue : 1~+~1~+~0 donne S~=~0 et COUT~=~1."),
            name("low_pass", "Low-Pass Filter", "Filtre passe-bas"),
            goal("low_pass",
                    "Let low frequencies through and cut the high ones: 0~dB at 10~Hz (1~dB~either~way), no bump of more than 1~dB, then 3~dB less at 1~kHz within~5~%%. The load is 100~kΩ. The bench then keeps the worst of what is left from 10~kHz to 1~MHz.",
                    "Laissez passer les graves et coupez les aigus : 0~dB à 10~Hz (à~1~dB~près), pas de bosse de plus de 1~dB, puis 3~dB de moins à 1~kHz, à~5~%%~près. La charge vaut 100~kΩ. Le banc retient ensuite le pire de ce qui reste de 10~kHz à 1~MHz."),
            name("comparator", "4-Bit Comparator", "Comparateur 4 bits"),
            goal("comparator",
                    "Compare two unsigned numbers from 0 to 15. LT is 1 if A~<~B, EQ if A~=~B, GT if A~>~B.",
                    "Comparez deux nombres sans signe de 0 à 15. LT vaut 1 si A~<~B, EQ si A~=~B, GT si A~>~B."),
            name("seven_segments", "Seven Segments", "Sept segments"),
            goal("seven_segments",
                    "Light the segments that draw the digit D, from 0 to 9. SEG bit 0 is segment a, bit 6 is segment g: 1 is 0000110, 6 and 9 keep their tail. Above 9, anything goes.",
                    "Allumez les segments qui dessinent le chiffre D, de 0 à 9. Le bit 0 de SEG est le segment a, le bit 6 le segment g : 1 s'écrit 0000110, le 6 et le 9 ont leur barre. Au-delà de 9, tout est permis."),
            name("schmitt_trigger", "Schmitt Trigger", "Trigger de Schmitt"),
            goal("schmitt_trigger",
                    "OUT flips when IN rises past 3~V, and flips back only when IN falls below 2~V, each within~5~%%. Inverting or not. Low is under 1~V, high above 3~V, whatever IN is, with a 10~kΩ load.",
                    "OUT bascule quand IN dépasse 3~V en montant, et ne revient que quand IN passe sous 2~V en descendant, à~5~%%~près. Inverseur ou non. Niveau bas sous 1~V, haut au-dessus de 3~V, quelle que soit IN. La charge vaut 10~kΩ."),
            name("decade_counter", "Decade Counter", "Compteur décimal"),
            goal("decade_counter",
                    "On each rising edge of CLK: back to 0 if RESET is 1, else one step forward if EN is 1. After 9 comes 0. CO is 1 while Q is 9.",
                    "À chaque front montant de CLK : retour à 0 si RESET vaut 1, sinon un pas en avant si EN vaut 1. Après 9 vient 0. CO vaut 1 tant que Q vaut 9."),
            name("voltage_reference", "3.3 V Reference", "Référence 3,3 V"),
            goal("voltage_reference",
                    "Hold 3.3~V within~5~%%, while VCC wanders from 9 to 15~V and the load draws from 0 to 5~mA. A divider follows its supply: you need something that does not.",
                    "Tenez 3,3~V à~5~%%~près, alors que VCC varie de 9 à 15~V et que la charge prend de 0 à 5~mA. Un pont diviseur suit son alimentation : il faut une pièce qui ne la suive pas."),
            name("adder", "8-Bit Adder", "Additionneur 8 bits"),
            goal("adder",
                    "Add two bytes and an incoming carry. COUT is the ninth bit of the sum. Few transistors or a short path: rarely both.",
                    "Additionnez deux octets et une retenue entrante. COUT est le neuvième bit de la somme. Peu de transistors ou un chemin court : rarement les deux."),
            name("amplifier", "Amplifier ×10", "Amplificateur ×10"),
            goal("amplifier",
                    "Multiply the input by 10 within~5~%%, from 20~Hz to 20~kHz, inverting or not. With 0.5~V in, the 5~V sine coming out has less than 1~%% distortion. The load is 10~kΩ.",
                    "Multipliez l'entrée par 10 à~5~%%~près, de 20~Hz à 20~kHz, inverseur ou non. Avec 0,5~V en entrée, la sinusoïde de 5~V qui sort a moins de 1~%% de distorsion. La charge vaut 10~kΩ."),
            name("crc8", "CRC-8", "CRC-8"),
            goal("crc8",
                    "Sign a stream of bits. On each rising edge, D enters, most significant bit first, into the CRC of polynomial x⁸~+~x²~+~x~+~1. RESET puts it back to 0.",
                    "Signez une suite de bits. À chaque front montant, D entre, bit de poids fort d'abord, dans le CRC de polynôme x⁸~+~x²~+~x~+~1. RESET le remet à 0."),
            name("oscillator", "1 kHz Oscillator", "Oscillateur 1 kHz"),
            goal("oscillator",
                    "Oscillate at 1~kHz within~5~%%, at least 2~V peak to peak, while the supply goes from 4.5 to 5.5~V. It must start on its own within 20~ms, and live on the supply, not on the charge of a capacitor. The load is 100~kΩ.",
                    "Oscillez à 1~kHz à~5~%%~près, 2~V crête à crête au moins, avec une alimentation de 4,5 à 5,5~V. Le circuit démarre seul en moins de 20~ms, et vit sur l'alimentation, pas sur la charge d'un condensateur. La charge vaut 100~kΩ."),
            name("multiplier", "4-Bit Multiplier", "Multiplieur 4 bits"),
            goal("multiplier",
                    "Multiply two unsigned numbers from 0 to 15. P holds the whole product, up to 225.",
                    "Multipliez deux nombres sans signe de 0 à 15. P contient tout le produit, jusqu'à 225."),
            name("band_pass", "Band-Pass Filter", "Filtre passe-bande"),
            goal("band_pass",
                    "Keep only one note: peak at 1~kHz within~5~%%, quality factor of 10 within~20~%%, 0~dB at the peak (3~dB~either~way). The load is 100~kΩ. The bench then keeps the worst of what is left from 10 to 100~Hz and from 10~kHz to 1~MHz.",
                    "Ne gardez qu'une note : sommet à 1~kHz à~5~%%~près, facteur de qualité de 10 à~20~%%~près, 0~dB au sommet (à~3~dB~près). La charge vaut 100~kΩ. Le banc retient ensuite le pire de ce qui reste de 10 à 100~Hz et de 10~kHz à 1~MHz."),
            name("serial_receiver", "Serial Receiver", "Récepteur série"),
            goal("serial_receiver",
                    "Read bytes sent on one wire: RX rests at 1, then a start bit at 0, 8~bits from least to most significant, a stop bit at 1. Each lasts 8~cycles of CLK, give or take 2~%%. For each byte, VALID is 1 for one cycle, with DATA, during the stop bit or the 8~cycles after it. A glitch of one cycle is not a start; a byte without its stop bit is not announced. RESET restarts everything, even in the middle of a byte.",
                    "Lisez des octets envoyés sur un seul fil : RX repose à 1, puis un bit de départ à 0, 8~bits du poids faible au poids fort, un bit d'arrêt à 1. Chacun dure 8~cycles de CLK, à~2~%%~près. Pour chaque octet, VALID vaut 1 pendant un cycle, avec DATA, durant le bit d'arrêt ou les 8~cycles suivants. Un parasite d'un cycle n'est pas un départ ; un octet sans bit d'arrêt n'est pas annoncé. RESET relance tout, même au milieu d'un octet."),
            name("alu", "8-Bit ALU", "UAL 8 bits"),
            goal("alu",
                    "The heart of a processor. OP chooses Y: 0 is A~+~B, 1 is A~-~B, 2 is A~AND~B, 3 is A~OR~B, 4 is A~XOR~B, 5 is 1 if A~<~B unsigned, else 0. ZERO is 1 when Y is 0. Codes 6 and 7 are free.",
                    "Le cœur d'un processeur. OP choisit Y : 0 donne A~+~B, 1 donne A~-~B, 2~A~ET~B, 3~A~OU~B, 4~A~OU~exclusif~B, 5 donne 1 si A~<~B sans signe, sinon 0. ZERO vaut 1 quand Y vaut 0. Les codes 6 et 7 sont libres."));

    private static final List<Text> SCREEN = List.of(
            new Text("block.siliciumcraft.challenge_bench", "Challenge Bench", "Banc de défis"),
            screen("title", "Challenge Bench", "Banc de défis"),
            screen("count", "%s of %s passed", "%s sur %s réussis"),
            screen("level.starter", "Starter", "Premiers circuits"),
            screen("level.confirmed", "Confirmed", "Confirmé"),
            screen("level.expert", "Expert", "Expert"),

            screen("tab.brief", "Brief", "Énoncé"),
            screen("tab.result", "Result", "Résultat"),
            screen("tab.ranking", "Ranking", "Classement"),
            screen("submit", "Try it", "Essayer"),
            screen("submit.tip", "The bench tries the plan. Nothing is consumed: neither the plan nor any part.",
                    "Le banc essaie le plan. Rien n'est consommé : ni le plan, ni les composants."),
            screen("no_plan.logic", "No logic plan on you", "Aucun plan logique sur vous"),
            screen("no_plan.schematic", "No electronic plan on you", "Aucun plan électronique"),

            screen("plan.combinational", "Logic plan, without memory.", "Plan logique, sans mémoire."),
            screen("plan.sequential", "Logic plan. CLK drives the D flip-flops directly; no latches.",
                    "Plan logique. CLK va tout droit aux bascules D ; pas de verrou."),
            screen("plan.logic_5v", "Electronic plan in 5~V: CMOS, TTL or RTL technology.",
                    "Plan électronique en 5~V : technologie CMOS, TTL ou RTL."),
            screen("plan.audio_12v", "Electronic plan in Audio technology: VCC~=~+12~V, VEE~=~-12~V.",
                    "Plan électronique en technologie Audio : VCC~=~+12~V, VEE~=~-12~V."),
            screen("ports.inputs", "Inputs: %s", "Entrées : %s"),
            screen("ports.outputs", "Outputs: %s", "Sorties : %s"),
            screen("reward", "First success: %s experience points", "Première réussite : %s points d'expérience"),

            screen("column.measure", "Measure", "Mesure"),
            screen("column.obtained", "Yours", "Obtenu"),
            screen("column.reference", "Ref.", "Réf."),
            screen("column.record", "Record", "Record"),
            screen("column.before", "Before", "Avant"),
            screen("metric.parts", "Parts", "Pièces"),
            screen("metric.parts.help", "parts to solder; the transistors, for a logic plan",
                    "composants à souder ; les transistors, pour un plan logique"),
            screen("metric.delay", "Delay", "Retard"),
            screen("metric.delay.help", "time along the slowest path", "durée du chemin le plus lent"),
            screen("metric.frequency", "Clock", "Horloge"),
            screen("metric.frequency.help", "highest clock frequency", "plus haute fréquence d'horloge"),
            screen("metric.energy", "Energy", "Énergie"),
            screen("metric.energy.help", "average energy of one operation or one clock cycle",
                    "énergie moyenne d'un calcul ou d'un cycle d'horloge"),
            screen("metric.error", "Error", "Écart"),
            screen("metric.error.help", "largest deviation from the requested value",
                    "plus grand écart à la valeur demandée"),
            screen("metric.rejection", "Cut", "Coupure"),
            screen("metric.rejection.help", "how much the filter weakens what it must stop, at worst",
                    "affaiblissement de ce que le filtre doit arrêter, dans le pire cas"),
            screen("metric.power", "Power", "Puissance"),
            screen("metric.power.help", "highest power used during the trial",
                    "plus grande puissance consommée pendant l'essai"),

            screen("no_result", "Choose a plan below, then try it.", "Choisissez un plan ci-dessous, puis essayez-le."),
            screen("running", "Trying… a few seconds at most, unless others are waiting.",
                    "Essai en cours… quelques secondes au plus, sauf si d'autres joueurs attendent."),
            screen("passed", "Passed", "Réussi"),
            screen("failed", "Failed", "Raté"),
            screen("crashed", "Bench error: the server log has the details",
                    "Erreur du banc : le journal du serveur la décrit"),
            screen("not_started.no_plan", "This plan is no longer in your inventory",
                    "Ce plan n'est plus dans votre inventaire"),
            screen("not_started.busy", "Your previous trial is still running", "Votre essai précédent n'est pas fini"),
            screen("not_started.queue_full", "Too many players are waiting: try again in a moment",
                    "Trop de joueurs attendent : réessayez dans un instant"),
            screen("notice", "Challenge “%s”: %s", "Défi « %s » : %s"),
            screen("record_beaten", "You beat your own record!", "Vous battez votre record !"),
            screen("reference_beaten", "Better than the reference circuit on one measure at least.",
                    "Mieux que le circuit de référence, sur une mesure au moins."),
            screen("copied", "Another player already submitted this circuit: it counts for you, not for the ranking.",
                    "Un autre joueur a déjà présenté ce circuit : il compte pour vous, pas pour le classement."),
            screen("experience", "+%s experience points", "+%s points d'expérience"),

            screen("ranking.loading", "Asking the server…", "Demande au serveur…"),
            screen("ranking.empty", "Nobody yet: the first place is free.", "Personne encore : la première place est libre."),
            screen("ranking.own", "Your rank: %s of %s", "Votre rang : %s sur %s"),
            screen("ranking.unranked", "No record under your name here.", "Aucun record à votre nom ici."),
            screen("ranking.lower", "← better", "← mieux"),
            screen("ranking.higher", "better →", "mieux →"),
            screen("ranking.reference_mark", "| reference", "| référence"),
            screen("ranking.own_mark", "■ you", "■ vous"));

    private static final List<Text> FAILURES = List.of(
            screen("refused", "The plan has a fault:", "Le plan a un défaut :"),
            screen("detail", "Concerned: %s", "En cause : %s"),
            screen("condition", "During the trial: %s", "Pendant l'essai : %s"),
            screen("wrong_output", "One output is wrong.", "Une sortie est fausse."),
            screen("cycle", "Clock cycle: %s", "Cycle d'horloge : %s"),
            screen("inputs", "Inputs: %s", "Entrées : %s"),
            screen("expected", "Expected: %s", "Attendu : %s"),
            screen("obtained", "Obtained: %s", "Obtenu : %s"),
            screen("measured", "%s: %s", "%s : %s"),
            screen("not_found", "%s: impossible to measure", "%s : impossible à mesurer"),
            screen("between", "Allowed: from %s to %s", "Permis : de %s à %s"),
            screen("at_least", "Allowed: %s at least", "Permis : %s au moins"),
            screen("at_most", "Allowed: %s at most", "Permis : %s au plus"),
            screen("burnt", "%s would burn: %s for %s allowed", "%s grillerait : %s pour %s permis"),

            screen("rule.missing_ports", "The ports are not the ones of the brief. Names and widths must be exact.",
                    "Les ports ne sont pas ceux de l'énoncé. Noms et largeurs doivent être exacts."),
            screen("rule.extra_inputs", "The bench does not know these inputs or jacks: remove them.",
                    "Le banc ne connaît pas ces entrées ou ces prises : retirez-les."),
            screen("rule.has_memory", "This challenge asks for a circuit without memory.",
                    "Ce défi demande un circuit sans mémoire."),
            screen("rule.latch", "Only D flip-flops may remember here: no latches.",
                    "Seules les bascules D ont le droit de mémoriser ici : pas de verrou."),
            screen("rule.clock", "CLK must go straight to the clock of the flip-flops, and nowhere else.",
                    "CLK doit aller tout droit à l'horloge des bascules, et nulle part ailleurs."),
            screen("rule.loop", "A loop does not go through any flip-flop: the bench cannot time it.",
                    "Une boucle ne passe par aucune bascule : le banc ne peut pas la chronométrer."),
            screen("rule.too_many_gates", "Too many gates for this bench.", "Trop de portes pour ce banc."),
            screen("rule.overworked", "The simulation asks for too much computing: simplify the circuit.",
                    "La simulation demande trop de calcul : simplifiez le circuit."),
            screen("rule.wrong_supply", "The plan is not in the technology of the brief.",
                    "Le plan n'est pas dans la technologie de l'énoncé."),
            screen("rule.no_rest_point", "The circuit finds no stable state.", "Le circuit ne trouve pas d'état stable."),
            screen("rule.no_oscillation", "OUT does not oscillate, or not steadily.",
                    "OUT n'oscille pas, ou pas régulièrement."),
            screen("rule.never_switches", "OUT never flips.", "OUT ne bascule jamais."),
            screen("rule.runs_down", "The circuit lives on the charge of its capacitors, not on the supply: it is about to stop.",
                    "Le circuit vit sur la charge de ses condensateurs, pas sur l'alimentation : il va s'arrêter."),

            screen("check.output_voltage", "Output voltage", "Tension de sortie"),
            screen("check.cutoff", "Cutoff frequency", "Fréquence de coupure"),
            screen("check.centre", "Frequency of the peak", "Fréquence du sommet"),
            screen("check.gain", "Gain", "Gain"),
            screen("check.frequency", "Frequency", "Fréquence"),
            screen("check.swing", "Output swing", "Amplitude de sortie"),
            screen("check.high_threshold", "Threshold when IN rises", "Seuil quand IN monte"),
            screen("check.low_threshold", "Threshold when IN falls", "Seuil quand IN descend"),
            screen("check.low_level", "Low level", "Niveau bas"),
            screen("check.high_level", "High level", "Niveau haut"),
            screen("check.quality", "Quality factor", "Facteur de qualité"),
            screen("check.distortion", "Distortion", "Distorsion"));

    static final List<Text> ALL = Stream.of(GOALS, SCREEN, FAILURES).flatMap(List::stream).toList();

    private ChallengeTexts() {
        // Classe utilitaire : pas d'instance.
    }

    private static Text screen(String key, String english, String french) {
        return new Text("screen.siliciumcraft.challenges." + key, english, french);
    }

    private static Text name(String challenge, String english, String french) {
        return new Text("challenge.siliciumcraft." + challenge, english, french);
    }

    private static Text goal(String challenge, String english, String french) {
        return new Text("challenge.siliciumcraft." + challenge + ".goal", english, french);
    }
}
