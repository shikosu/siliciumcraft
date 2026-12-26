package eu.teovidal.siliciumcraft.client.tutorial;

import java.util.List;

import eu.teovidal.siliciumcraft.client.tutorial.Director.Shown;
import eu.teovidal.siliciumcraft.client.tutorial.TutorialCircuits.LightSensor;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModItems;
import net.createmod.catnip.math.Pointing;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/** Tutoriel des capteurs et du convertisseur 8 bits ({@code docs/08}). */
final class SensorTutorials {

    private static final BlockPos BOARD = new BlockPos(2, 1, 1);
    private static final Vec3 SHEET = new Vec3(4, 1.6, 2.5);
    private static final Vec3 CAPTION = new Vec3(2.5, 1, 0.5);

    private SensorTutorials() {
        // Classe utilitaire : pas d'instance.
    }

    static List<Tutorial> all() {
        return List.of(new Tutorial("sensors", TutorialTopic.BOARDS,
                "Measuring light and heat", "Mesurer la lumière et la chaleur",
                new Stage(5).put(BOARD.getX(), 1, BOARD.getZ(), ModBlocks.PCB.get(), Direction.NORTH),
                List.of(ModItems.LDR, ModItems.THERMISTOR), SensorTutorials::sensors));
    }

    private static void sensors(Director d) {
        d.reveal(Direction.UP, BOARD);
        d.say(d.center(BOARD),
                "A board can carry a photoresistor or a thermistor: it then senses the world around it.",
                "Une carte peut porter une photorésistance ou une thermistance : elle sent alors ce qui l'entoure.");
        Shown sheet = d.draw(SHEET, Pointing.LEFT, LightSensor.drawing());
        d.say(CAPTION,
                "A voltage divider: the more light, the less resistance, and the higher the middle point.",
                "Un pont diviseur : plus il fait clair, moins la LDR résiste, et plus le milieu monte.");
        d.say(CAPTION,
                "Set this output to 8-bit ADC: it sends the voltage as a number from 0 to 255 on 8 wires.",
                "Mettez la sortie sur « CAN 8 bits » : la tension part en nombre, de 0 à 255, sur 8 fils.");
        d.say(CAPTION,
                "A bus cable carries this number to your logic gates or to your processor.",
                "Un câble bus porte ce nombre à vos portes logiques ou à votre processeur.");
        d.tip(CAPTION,
                "In the editor, the light and temperature of a part are for the preview only.",
                "Dans l'éditeur, la lumière et la température du composant ne servent qu'à l'aperçu.");
        d.stop(sheet);
    }
}
