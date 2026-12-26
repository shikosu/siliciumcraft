package eu.teovidal.siliciumcraft.sim.cpu;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HexFormat;

/** Contenu d'une mémoire morte. Immuable : plusieurs ordinateurs peuvent partager la même image. */
public final class RomImage {

    /** Mémoire effacée : une EPROM vierge ne contient que des 1. */
    private static final int ERASED = -1;
    private static final int WORD_BYTES = 4;

    public static final RomImage EMPTY = of(new byte[0]);

    private final int[] words;
    private final int size;
    private final String sha256;

    private RomImage(int[] words, int size, String sha256) {
        this.words = words;
        this.size = size;
        this.sha256 = sha256;
    }

    /** @param bytes programme, premier octet à l'adresse 0 ; copié */
    public static RomImage of(byte[] bytes) {
        byte[] padded = new byte[Math.ceilDiv(bytes.length, WORD_BYTES) * WORD_BYTES];
        Arrays.fill(padded, (byte) ERASED);
        System.arraycopy(bytes, 0, padded, 0, bytes.length);
        int[] words = new int[padded.length / WORD_BYTES];
        ByteBuffer.wrap(padded).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().get(words);
        return new RomImage(words, bytes.length, sha256(bytes));
    }

    /** @return l'empreinte SHA-256 en hexadécimal : elle identifie un programme */
    public static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible); // toute JVM fournit SHA-256
        }
    }

    /** @return taille en octets */
    public int size() {
        return size;
    }

    /** @return le mot à cet indice ; {@code 0xFFFFFFFF} après la fin du programme */
    public int word(int index) {
        return index < words.length ? words[index] : ERASED;
    }

    public String sha256() {
        return sha256;
    }
}
