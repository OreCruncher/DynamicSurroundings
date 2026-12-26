import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Shortest strong path from a GC root (or a class's static field) to each instance of a class, in an HPROF heap dump,
 * such as the clientLeakCheck's leak-check.hprof: what holds a world that should have gone.
 * Reference.referent is not followed, so weak and soft references don't count as holding.
 * <p>
 * Usage (a single-file program, no build): "$JAVA_HOME/bin/java" -Xmx24g scripts/HprofPaths.java &lt;dump.hprof&gt; &lt;class name&gt; [max paths]
 * <br>e.g. "$JAVA_HOME/bin/java" -Xmx24g scripts/HprofPaths.java run-bench/bench-results/leak-check-.../leak-check.hprof
 * net.minecraft.client.multiplayer.WorldClient 5 (with the dev run's names)
 * <p>
 * Needs Java 21 or later (Gradle's JDK 25 does). The dump is memory-mapped; the object index takes some 10 GB of heap for a 1.2 GB dump, about a minute.
 */
public class HprofPaths {
    static ByteBuffer[] chunks;
    static final long CHUNK = 1L << 30;
    static int idSize;

    static int u1(long p) { return chunks[(int) (p / CHUNK)].get((int) (p % CHUNK)) & 0xFF; }
    static int u2(long p) { return (u1(p) << 8) | u1(p + 1); }
    static int u4(long p) { return (u1(p) << 24) | (u1(p + 1) << 16) | (u1(p + 2) << 8) | u1(p + 3); }
    static long u8(long p) { return ((long) u4(p) << 32) | (u4(p + 4) & 0xFFFFFFFFL); }
    static long id(long p) { return idSize == 8 ? u8(p) : (u4(p) & 0xFFFFFFFFL); }
    static int size(int type) {
        return switch (type) { case 2 -> idSize; case 4, 8 -> 1; case 5, 9 -> 2; case 6, 10 -> 4; case 7, 11 -> 8; default -> throw new IllegalStateException("type " + type); };
    }

    static final class Cls {
        long id, superId; String name;
        int[] fieldTypes; long[] fieldNames;
        List<long[]> statics = new ArrayList<>(); // {nameId, value}
        boolean isRef;
    }

    static Map<Long, Long> strings = new HashMap<>();
    static Map<Long, Long> classNames = new HashMap<>();
    static Map<Long, Cls> classes = new HashMap<>();
    // objects: id -> offset of the record (after the tag); tag kept in kinds
    static Map<Long, Integer> index = new HashMap<>(1 << 24);
    static long[] offsets = new long[1 << 24];
    static byte[] kinds = new byte[1 << 24];
    static long[] ids = new long[1 << 24];
    static int count;
    static List<long[]> roots = new ArrayList<>(); // {id, rootType}

    static Map<Long, String> strCache = new HashMap<>();
    static long fileLen;

    static String string(long sid) {
        return strCache.computeIfAbsent(sid, k -> {
            Long at = strings.get(k);
            if (at == null) return "?";
            long start = at >>> 24, len = at & 0xFFFFFF;
            byte[] b = new byte[(int) len];
            for (int i = 0; i < len; i++) b[i] = (byte) u1(start + i);
            return new String(b, StandardCharsets.UTF_8);
        });
    }

    static void add(long oid, long off, int kind) {
        if (count == offsets.length) {
            offsets = Arrays.copyOf(offsets, count * 2);
            kinds = Arrays.copyOf(kinds, count * 2);
            ids = Arrays.copyOf(ids, count * 2);
        }
        index.put(oid, count);
        offsets[count] = off;
        kinds[count] = (byte) kind;
        ids[count] = oid;
        count++;
    }

    public static void main(String[] args) throws Exception {
        if (args.length < 2) {
            System.err.println("usage: java -Xmx24g HprofPaths.java <dump.hprof> <class name with dots> [max paths]");
            System.exit(2);
        }
        String target = args[1].replace('.', '/');
        int maxPaths = args.length > 2 ? Integer.parseInt(args[2]) : 10;
        try (var raf = new RandomAccessFile(args[0], "r"); var ch = raf.getChannel()) {
            fileLen = ch.size();
            int n = (int) ((fileLen + CHUNK - 1) / CHUNK);
            chunks = new ByteBuffer[n];
            // Overlapping maps would be simpler; byte-wise reads cross chunks through u1 anyway
            for (int i = 0; i < n; i++)
                chunks[i] = ch.map(FileChannel.MapMode.READ_ONLY, i * CHUNK, Math.min(CHUNK, fileLen - i * CHUNK));
        }
        long p = 0;
        while (u1(p) != 0) p++;
        p++;
        idSize = u4(p);
        p += 4 + 8;
        while (p < fileLen) {
            int tag = u1(p);
            long len = u4(p + 5) & 0xFFFFFFFFL;
            long body = p + 9;
            if (tag == 0x01) {
                long sid = id(body);
                long start = body + idSize, slen = len - idSize;
                strings.put(sid, (start << 24) | slen);
            } else if (tag == 0x02) {
                classNames.put(id(body + 4), id(body + 4 + idSize + 4));
            } else if (tag == 0x0C || tag == 0x1C) {
                parseHeap(body, body + len);
            }
            p = body + len;
        }
        for (var c : classes.values()) c.name = string(classNames.getOrDefault(c.id, 0L));
        for (var c : classes.values()) {
            for (Cls k = c; k != null; k = classes.get(k.superId))
                if ("java/lang/ref/Reference".equals(k.name)) { c.isRef = true; break; }
        }
        System.out.println("objects " + count + ", classes " + classes.size() + ", roots " + roots.size());

        // Targets
        Set<Integer> targets = new HashSet<>();
        for (int i = 0; i < count; i++)
            if (kinds[i] == 0x21) {
                Cls c = classes.get(id(offsets[i] + idSize + 4));
                if (c != null && c.name.equals(target)) targets.add(i);
            }
        System.out.println("targets " + targets.size());

        // BFS: nodes are object indices; class statics are edges from a pseudo parent -2 - classIndex
        int[] parent = new int[count];
        Arrays.fill(parent, -1);
        String[] via = new String[count];
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        Map<Integer, String> rootOf = new HashMap<>();
        // GC roots first (threads, JNI), then class statics
        for (long[] r : roots) {
            Integer i = index.get(r[0]);
            if (i != null && parent[i] == -1) {
                parent[i] = i;
                rootOf.put(i, "GC root type 0x" + Long.toHexString(r[1]));
                queue.add(i);
            }
        }
        for (var c : classes.values())
            for (long[] s : c.statics) {
                Integer i = index.get(s[1]);
                if (i != null && parent[i] == -1) {
                    parent[i] = i;
                    rootOf.put(i, "static " + c.name.replace('/', '.') + "." + string(s[0]));
                    queue.add(i);
                }
            }
        int found = 0;
        while (!queue.isEmpty() && found < targets.size()) {
            int i = queue.poll();
            if (targets.contains(i)) found++;
            forEachRef(i, (child, label) -> {
                Integer j = index.get(child);
                if (j != null && parent[j] == -1) {
                    parent[j] = i;
                    via[j] = label;
                    queue.add(j);
                }
            });
        }
        int shown = 0;
        for (int t : targets) {
            if (shown++ >= maxPaths) break;
            System.out.println("\n=== " + target + " @" + Long.toHexString(ids[t]));
            if (parent[t] == -1) { System.out.println("  (unreachable through strong refs)"); continue; }
            List<String> lines = new ArrayList<>();
            int k = t;
            while (parent[k] != k) {
                lines.add("  " + describe(k) + "   <- ." + via[k] + " of");
                k = parent[k];
            }
            lines.add("  " + describe(k) + "   <- " + rootOf.get(k));
            for (String line : lines) System.out.println(line);
        }
    }

    static String describe(int i) {
        if (kinds[i] == 0x21) {
            Cls c = classes.get(id(offsets[i] + idSize + 4));
            return (c == null ? "?" : c.name.replace('/', '.')) + "@" + Long.toHexString(ids[i]);
        }
        Cls c = classes.get(id(offsets[i] + idSize + 4 + 4));
        return (c == null ? "Object[]" : c.name.replace('/', '.')) + "@" + Long.toHexString(ids[i]);
    }

    interface RefSink { void ref(long child, String label); }

    static void forEachRef(int i, RefSink sink) {
        long p = offsets[i];
        if (kinds[i] == 0x22) {
            int n = u4(p + idSize + 4);
            long e = p + idSize + 4 + 4 + idSize;
            for (int k = 0; k < n; k++) {
                long child = id(e + (long) k * idSize);
                if (child != 0) sink.ref(child, "[" + k + "]");
            }
            return;
        }
        Cls c = classes.get(id(p + idSize + 4));
        long q = p + idSize + 4 + idSize + 4;
        for (Cls k = c; k != null; k = classes.get(k.superId)) {
            for (int f = 0; f < k.fieldTypes.length; f++) {
                int type = k.fieldTypes[f];
                if (type == 2) {
                    long child = id(q);
                    String name = string(k.fieldNames[f]);
                    if (child != 0 && !(c.isRef && "java/lang/ref/Reference".equals(k.name) && name.equals("referent")))
                        sink.ref(child, name);
                }
                q += size(type);
            }
        }
    }

    static void parseHeap(long p, long end) {
        while (p < end) {
            int sub = u1(p);
            p++;
            switch (sub) {
                case 0xFF -> { roots.add(new long[]{id(p), sub}); p += idSize; }
                case 0x01 -> { roots.add(new long[]{id(p), sub}); p += 2L * idSize; }
                case 0x02, 0x03 -> { roots.add(new long[]{id(p), sub}); p += idSize + 8; }
                case 0x04, 0x06 -> { roots.add(new long[]{id(p), sub}); p += idSize + 4; }
                case 0x05, 0x07 -> { roots.add(new long[]{id(p), sub}); p += idSize; }
                case 0x08 -> { roots.add(new long[]{id(p), sub}); p += idSize + 8; }
                case 0x20 -> {
                    Cls c = new Cls();
                    c.id = id(p);
                    c.superId = id(p + idSize + 4);
                    long q = p + idSize + 4 + 6L * idSize + 4;
                    int cp = u2(q); q += 2;
                    for (int k = 0; k < cp; k++) { int t = u1(q + 2); q += 3 + size(t); }
                    int ns = u2(q); q += 2;
                    for (int k = 0; k < ns; k++) {
                        long name = id(q); int t = u1(q + idSize);
                        if (t == 2) c.statics.add(new long[]{name, id(q + idSize + 1)});
                        q += idSize + 1 + size(t);
                    }
                    int nf = u2(q); q += 2;
                    c.fieldTypes = new int[nf]; c.fieldNames = new long[nf];
                    for (int k = 0; k < nf; k++) { c.fieldNames[k] = id(q); c.fieldTypes[k] = u1(q + idSize); q += idSize + 1; }
                    classes.put(c.id, c);
                    p = q;
                }
                case 0x21 -> {
                    add(id(p), p, 0x21);
                    int nb = u4(p + idSize + 4 + idSize);
                    p += idSize + 4 + idSize + 4 + (nb & 0xFFFFFFFFL);
                }
                case 0x22 -> {
                    add(id(p), p, 0x22);
                    int nEl = u4(p + idSize + 4);
                    p += idSize + 4 + 4 + idSize + (long) nEl * idSize;
                }
                case 0x23 -> {
                    int nEl = u4(p + idSize + 4);
                    int t = u1(p + idSize + 8);
                    p += idSize + 4 + 4 + 1 + (long) nEl * size(t);
                }
                default -> throw new IllegalStateException("sub tag 0x" + Integer.toHexString(sub) + " at " + p);
            }
        }
    }
}
