package eu.teovidal.siliciumcraft.sim.board;

/**
 * Face d'une carte qui peut porter des signaux, relative à son orientation : l'avant regarde le
 * joueur qui l'a posée. L'arrière n'y figure pas, il est réservé à l'alimentation.
 */
public enum BoardFace {
    FRONT, LEFT, RIGHT, TOP, BOTTOM
}
