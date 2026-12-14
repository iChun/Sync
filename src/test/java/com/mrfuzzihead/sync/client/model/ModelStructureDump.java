package com.mrfuzzihead.sync.client.model;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelBox;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.model.PositionTextureVertex;
import net.minecraft.client.model.TexturedQuad;
import net.minecraft.util.Vec3;

/**
 * Produces a canonical, order-independent description of every {@link ModelRenderer} reachable from a model object,
 * including the geometry of the boxes it contains and the texture coordinates of their quads.
 * <p>
 * This exists to prove that a pure refactor of the model classes (moving renderer construction into a shared base,
 * de-duplicating builder loops) did not change a single renderer, rotation or box. Renderers are serialised, then
 * sorted lexicographically, so declaration order and field names do not matter — only the resulting geometry does.
 * </p>
 */
public final class ModelStructureDump {

    private ModelStructureDump() {}

    /** Dumps a model into a canonical, sorted, newline-separated description. */
    public static String dump(Object model) {
        Map<Object, Boolean> seen = new IdentityHashMap<>();
        List<ModelRenderer> renderers = new ArrayList<>();
        collect(model, seen, renderers);

        List<String> lines = new ArrayList<>(renderers.size());
        int boxes = 0;
        for (ModelRenderer renderer : renderers) {
            lines.add(describe(renderer));
            boxes += renderer.cubeList.size();
        }

        Collections.sort(lines);

        StringBuilder out = new StringBuilder(lines.size() * 96);
        for (String line : lines) {
            out.append(line)
                .append('\n');
        }
        return out.toString();
    }

    /** Number of non-null renderers in the dump, for a human-readable assertion message. */
    public static int rendererCount(Object model) {
        Map<Object, Boolean> seen = new IdentityHashMap<>();
        List<ModelRenderer> renderers = new ArrayList<>();
        collect(model, seen, renderers);
        return renderers.size();
    }

    /** Total number of boxes across the renderers, for a human-readable assertion message. */
    public static int boxCount(Object model) {
        Map<Object, Boolean> seen = new IdentityHashMap<>();
        List<ModelRenderer> renderers = new ArrayList<>();
        collect(model, seen, renderers);
        int boxes = 0;
        for (ModelRenderer renderer : renderers) {
            boxes += renderer.cubeList.size();
        }
        return boxes;
    }

    /** Hex-encoded SHA-256 of the canonical dump. */
    public static String sha256(String dump) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(dump.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                hex.append(String.format(Locale.ROOT, "%02x", b & 0xFF));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is required by the JRE", e);
        }
    }

    private static void collect(Object value, Map<Object, Boolean> seen, List<ModelRenderer> out) {
        if (value == null || seen.put(value, Boolean.TRUE) != null) {
            return;
        }

        if (value instanceof ModelRenderer) {
            ModelRenderer renderer = (ModelRenderer) value;
            out.add(renderer);
            if (renderer.childModels != null) {
                for (Object child : renderer.childModels) {
                    collect(child, seen, out);
                }
            }
            return;
        }

        if (value instanceof ModelBase) {
            collectFields(value, value.getClass(), seen, out);
            return;
        }

        Class<?> type = value.getClass();
        if (type.isArray()) {
            int length = Array.getLength(value);
            for (int i = 0; i < length; i++) {
                collect(Array.get(value, i), seen, out);
            }
            return;
        }

        if (value instanceof Iterable) {
            for (Object element : (Iterable<?>) value) {
                collect(element, seen, out);
            }
        }
    }

    private static void collectFields(Object owner, Class<?> type, Map<Object, Boolean> seen, List<ModelRenderer> out) {
        if (type == null || type == Object.class) {
            return;
        }

        collectFields(owner, type.getSuperclass(), seen, out);

        Field[] fields = type.getDeclaredFields();
        // Field order is not specified by the JVM, so sort by name to keep the walk deterministic.
        java.util.Arrays.sort(
            fields,
            (a, b) -> a.getName()
                .compareTo(b.getName()));
        for (Field field : fields) {
            if (Modifier.isStatic(field.getModifiers())) {
                continue;
            }
            if (!isModelField(field.getType())) {
                continue;
            }
            try {
                field.setAccessible(true);
                collect(field.get(owner), seen, out);
            } catch (IllegalAccessException e) {
                throw new IllegalStateException("Unable to read model field " + field.getName(), e);
            }
        }
    }

    private static boolean isModelField(Class<?> type) {
        if (ModelRenderer.class.isAssignableFrom(type) || ModelBase.class.isAssignableFrom(type)) {
            return true;
        }
        if (type.isArray()) {
            return isModelField(type.getComponentType());
        }
        return Iterable.class.isAssignableFrom(type) || List.class.isAssignableFrom(type);
    }

    private static String describe(ModelRenderer renderer) {
        StringBuilder text = new StringBuilder(256);
        text.append("tw=")
            .append(f(renderer.textureWidth))
            .append(" th=")
            .append(f(renderer.textureHeight))
            .append(" rp=")
            .append(f(renderer.rotationPointX))
            .append(',')
            .append(f(renderer.rotationPointY))
            .append(',')
            .append(f(renderer.rotationPointZ))
            .append(" ra=")
            .append(f(renderer.rotateAngleX))
            .append(',')
            .append(f(renderer.rotateAngleY))
            .append(',')
            .append(f(renderer.rotateAngleZ))
            .append(" off=")
            .append(f(renderer.offsetX))
            .append(',')
            .append(f(renderer.offsetY))
            .append(',')
            .append(f(renderer.offsetZ))
            .append(" mirror=")
            .append(renderer.mirror)
            .append(" show=")
            .append(renderer.showModel)
            .append(" hidden=")
            .append(renderer.isHidden)
            .append(" box=")
            .append(renderer.boxName);

        for (ModelBox box : renderer.cubeList) {
            text.append(" | box{")
                .append(f(box.posX1))
                .append(',')
                .append(f(box.posY1))
                .append(',')
                .append(f(box.posZ1))
                .append(" -> ")
                .append(f(box.posX2))
                .append(',')
                .append(f(box.posY2))
                .append(',')
                .append(f(box.posZ2))
                .append('}');
            appendQuads(text, box);
        }

        return text.toString();
    }

    private static void appendQuads(StringBuilder text, ModelBox box) {
        PositionTextureVertex[] vertices = readArray(box, PositionTextureVertex[].class);
        TexturedQuad[] quads = readArray(box, TexturedQuad[].class);
        if (quads == null) {
            return;
        }

        for (TexturedQuad quad : quads) {
            if (quad == null || quad.vertexPositions == null) {
                continue;
            }
            text.append(" quad{");
            for (PositionTextureVertex vertex : quad.vertexPositions) {
                if (vertex == null) {
                    text.append("null;");
                    continue;
                }
                Vec3 vector = vertex.vector3D;
                text.append('(')
                    .append(f((float) vector.xCoord))
                    .append(',')
                    .append(f((float) vector.yCoord))
                    .append(',')
                    .append(f((float) vector.zCoord))
                    .append(",uv=")
                    .append(f(vertex.texturePositionX))
                    .append(',')
                    .append(f(vertex.texturePositionY))
                    .append(");");
            }
            text.append('}');
        }

        // The vertex array is only read to keep the dump honest if a future refactor changes the quad layout.
        if (vertices != null && vertices.length != quads.length * 4) {
            text.append(" vertices=")
                .append(vertices.length);
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> T[] readArray(Object owner, Class<T[]> type) {
        for (Class<?> current = owner.getClass(); current != null
            && current != Object.class; current = current.getSuperclass()) {
            for (Field field : current.getDeclaredFields()) {
                if (field.getType() == type) {
                    try {
                        field.setAccessible(true);
                        return (T[]) field.get(owner);
                    } catch (IllegalAccessException e) {
                        throw new IllegalStateException("Unable to read " + type.getSimpleName(), e);
                    }
                }
            }
        }
        return null;
    }

    private static String f(float value) {
        return String.format(Locale.ROOT, "%.6f", value);
    }
}
