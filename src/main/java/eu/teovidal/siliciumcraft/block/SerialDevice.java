package eu.teovidal.siliciumcraft.block;

/** Appareil accolé à un ordinateur, qui reçoit ce que le programme écrit sur la liaison série. */
public interface SerialDevice {

    /** @param bytes octets émis pendant le dernier tick, jamais vide */
    void receive(byte[] bytes);
}
