package eu.teovidal.siliciumcraft.sim.cpu.asm;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Les étiquettes d'un programme, pour le débogueur. Elles accompagnent le programme sans en faire partie :
 * un programme sans elles (importé, ou gravé avant le débogueur) s'exécute de la même façon.
 *
 * @param entries triées par adresse (sans signe) puis par nom, {@link #MAX_ENTRIES} au plus
 */
public record SymbolTable(List<Entry> entries) {

    public static final int MAX_ENTRIES = 1024;
    /** Longueur d'un nom, en caractères ; au-delà, il est coupé. */
    public static final int MAX_NAME_LENGTH = 31;

    /** « SYM1 », en tête du fichier. */
    private static final int MAGIC = 0x53594D31;
    private static final int HEADER_BYTES = Integer.BYTES + Short.BYTES;
    private static final int ENTRY_BYTES = Integer.BYTES + Byte.BYTES;
    /** Un caractère de l'assembleur fait au plus 3 octets en UTF-8. */
    private static final int MAX_NAME_BYTES = 3 * MAX_NAME_LENGTH;

    public static final SymbolTable EMPTY = new SymbolTable(List.of());

    public record Entry(int address, String name) {

        public Entry {
            if (name.length() > MAX_NAME_LENGTH) {
                name = name.substring(0, MAX_NAME_LENGTH);
            }
        }
    }

    public SymbolTable {
        entries = entries.stream()
                .sorted(Comparator.comparing(Entry::address, Integer::compareUnsigned).thenComparing(Entry::name))
                .limit(MAX_ENTRIES)
                .toList();
    }

    /** @param labels adresses des étiquettes, par nom ({@link AsmResult#labels}) */
    public static SymbolTable of(Map<String, Integer> labels) {
        return new SymbolTable(labels.entrySet().stream()
                .map(label -> new Entry(label.getValue(), label.getKey())).toList());
    }

    /** @return la première étiquette de cette adresse */
    public Optional<String> nameAt(int address) {
        int low = 0;
        int high = entries.size();
        while (low < high) {
            int middle = (low + high) >>> 1;
            if (Integer.compareUnsigned(entries.get(middle).address(), address) < 0) {
                low = middle + 1;
            } else {
                high = middle;
            }
        }
        return low < entries.size() && entries.get(low).address() == address
                ? Optional.of(entries.get(low).name()) : Optional.empty();
    }

    public OptionalInt addressOf(String name) {
        return entries.stream().filter(entry -> entry.name().equals(name)).mapToInt(Entry::address).findFirst();
    }

    /**
     * Ce qu'un joueur tape dans le débogueur : une étiquette, sinon une adresse en hexadécimal
     * ({@code 1000_0000}, {@code 0x40}). L'étiquette d'abord : « add » est aussi un nombre hexadécimal.
     */
    public OptionalInt resolve(String target) {
        String text = target.strip();
        OptionalInt label = addressOf(text);
        if (label.isPresent()) {
            return label;
        }
        String digits = text.replace("_", "");
        if (digits.startsWith("0x") || digits.startsWith("0X")) {
            digits = digits.substring(2);
        }
        if (!digits.matches("[0-9a-fA-F]{1,8}")) {
            return OptionalInt.empty();
        }
        return OptionalInt.of(Integer.parseUnsignedInt(digits, 16));
    }

    public byte[] encode() {
        List<byte[]> names = new ArrayList<>(entries.size());
        int size = HEADER_BYTES;
        for (Entry entry : entries) {
            byte[] name = entry.name().getBytes(StandardCharsets.UTF_8);
            names.add(name);
            size += ENTRY_BYTES + name.length;
        }
        ByteBuffer buffer = ByteBuffer.allocate(size).putInt(MAGIC).putShort((short) entries.size());
        for (int i = 0; i < entries.size(); i++) {
            buffer.putInt(entries.get(i).address()).put((byte) names.get(i).length).put(names.get(i));
        }
        return buffer.array();
    }

    /** @return vide si ces octets ne sont pas une table : un fichier de joueur peut contenir n'importe quoi */
    public static Optional<SymbolTable> decode(byte[] data) {
        ByteBuffer buffer = ByteBuffer.wrap(data);
        if (buffer.remaining() < HEADER_BYTES || buffer.getInt() != MAGIC) {
            return Optional.empty();
        }
        int count = Short.toUnsignedInt(buffer.getShort());
        if (count > MAX_ENTRIES) {
            return Optional.empty();
        }
        List<Entry> entries = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            if (buffer.remaining() < ENTRY_BYTES) {
                return Optional.empty();
            }
            int address = buffer.getInt();
            int length = Byte.toUnsignedInt(buffer.get());
            if (length > MAX_NAME_BYTES || length > buffer.remaining()) {
                return Optional.empty();
            }
            byte[] name = new byte[length];
            buffer.get(name);
            entries.add(new Entry(address, new String(name, StandardCharsets.UTF_8)));
        }
        return Optional.of(new SymbolTable(entries));
    }
}
