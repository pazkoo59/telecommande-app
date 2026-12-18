package fr.pazkoo.telecommande;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Mini encodeur / décodeur Protocol Buffers (juste ce qu'il faut pour le protocole Android TV). */
final class Proto {
    private Proto() {}

    static final class Out {
        private final ByteArrayOutputStream b = new ByteArrayOutputStream();

        private void raw(long v) {
            while ((v & ~0x7FL) != 0) {
                b.write((int) ((v & 0x7F) | 0x80));
                v >>>= 7;
            }
            b.write((int) v);
        }

        Out varint(int field, long v) {
            raw(((long) field << 3));
            raw(v);
            return this;
        }

        Out bytes(int field, byte[] d) {
            raw(((long) field << 3) | 2);
            raw(d.length);
            b.write(d, 0, d.length);
            return this;
        }

        Out str(int field, String s) {
            return bytes(field, s.getBytes(StandardCharsets.UTF_8));
        }

        Out msg(int field, Out o) {
            return bytes(field, o.toBytes());
        }

        byte[] toBytes() {
            return b.toByteArray();
        }
    }

    /** Champs décodés : numéro de champ -> liste de valeurs (Long pour un entier, byte[] sinon). */
    static Map<Integer, List<Object>> parse(byte[] d) {
        Map<Integer, List<Object>> m = new HashMap<>();
        int[] pos = {0};
        while (pos[0] < d.length) {
            long tag = readVarint(d, pos);
            int field = (int) (tag >>> 3);
            int wire = (int) (tag & 7);
            Object val;
            if (wire == 0) {
                val = readVarint(d, pos);
            } else if (wire == 2) {
                int len = (int) readVarint(d, pos);
                byte[] x = new byte[len];
                System.arraycopy(d, pos[0], x, 0, len);
                pos[0] += len;
                val = x;
            } else if (wire == 5) {
                byte[] x = new byte[4];
                System.arraycopy(d, pos[0], x, 0, 4);
                pos[0] += 4;
                val = x;
            } else if (wire == 1) {
                byte[] x = new byte[8];
                System.arraycopy(d, pos[0], x, 0, 8);
                pos[0] += 8;
                val = x;
            } else {
                throw new IllegalStateException("type de champ inconnu " + wire);
            }
            List<Object> l = m.get(field);
            if (l == null) {
                l = new ArrayList<>();
                m.put(field, l);
            }
            l.add(val);
        }
        return m;
    }

    private static long readVarint(byte[] d, int[] pos) {
        long r = 0;
        int shift = 0;
        while (true) {
            int c = d[pos[0]++] & 0xFF;
            r |= (long) (c & 0x7F) << shift;
            if ((c & 0x80) == 0) return r;
            shift += 7;
        }
    }

    static byte[] first(Map<Integer, List<Object>> m, int field) {
        List<Object> l = m.get(field);
        if (l == null || l.isEmpty() || !(l.get(0) instanceof byte[])) return null;
        return (byte[]) l.get(0);
    }

    static long firstInt(Map<Integer, List<Object>> m, int field, long def) {
        List<Object> l = m.get(field);
        if (l == null || l.isEmpty() || !(l.get(0) instanceof Long)) return def;
        return (Long) l.get(0);
    }

    /** Écrit un message précédé de sa longueur (varint), comme le fait le protocole Android TV. */
    static void writeFramed(OutputStream os, byte[] payload) throws IOException {
        ByteArrayOutputStream h = new ByteArrayOutputStream();
        long v = payload.length;
        while ((v & ~0x7FL) != 0) {
            h.write((int) ((v & 0x7F) | 0x80));
            v >>>= 7;
        }
        h.write((int) v);
        h.write(payload);
        os.write(h.toByteArray());
        os.flush();
    }

    static byte[] readFramed(InputStream is) throws IOException {
        long len = 0;
        int shift = 0;
        while (true) {
            int c = is.read();
            if (c < 0) throw new IOException("connexion fermée");
            len |= (long) (c & 0x7F) << shift;
            if ((c & 0x80) == 0) break;
            shift += 7;
        }
        if (len < 0 || len > 1_000_000) throw new IOException("message invalide");
        byte[] d = new byte[(int) len];
        int off = 0;
        while (off < d.length) {
            int n = is.read(d, off, d.length - off);
            if (n < 0) throw new IOException("connexion fermée");
            off += n;
        }
        return d;
    }
}
