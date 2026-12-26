package eu.teovidal.siliciumcraft.sim.board;

import java.util.List;

import eu.teovidal.siliciumcraft.sim.schematic.ErcException;

/** Plan vérifié et prêt à fonctionner. Immuable : des cartes identiques le partagent. */
public sealed interface CompiledBoard permits CompiledLogicBoard, CompiledAnalogBoard {

    List<BoardPort> ports();

    /** Met en service une carte neuve. */
    Board start(Pinout pinout);

    /**
     * Reprend une carte sauvegardée.
     *
     * @throws IllegalArgumentException si l'état n'est pas celui d'une carte de ce plan
     */
    Board resume(Pinout pinout, BoardState state);

    /**
     * Compile un plan et vérifie qu'on peut en faire une carte. Peut demander plus d'une seconde pour
     * un très gros plan : à ne pas appeler sur le fil du serveur.
     *
     * @throws ErcException si le plan est incomplet ou trop grand pour une carte
     */
    static CompiledBoard compile(BoardDesign design) {
        return switch (design) {
            case BoardDesign.Logic logic -> CompiledLogicBoard.compile(logic.design());
            case BoardDesign.Analog analog -> CompiledAnalogBoard.compile(analog.design());
        };
    }
}
