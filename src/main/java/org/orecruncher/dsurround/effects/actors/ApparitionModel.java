// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.effects.actors;

import net.minecraft.client.model.ModelBox;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.model.ModelVillager;
import net.minecraft.client.model.TexturedQuad;
import org.orecruncher.dsurround.lib.mc.Mth;

import javax.annotation.Nullable;
import java.lang.reflect.Field;

/**
 * The villager model's corners, posed as an apparition stands, for {@link ApparitionRenderer}: this line's stand-in for
 * the 26.x line's {@code ModelPart.render} into its own {@code VertexConsumer}. 1.12.2's model parts draw themselves
 * through display lists, each face handing its corners to the tessellator and drawing at once, so nothing can be caught
 * on the way; instead this walks the model's parts as {@link ModelRenderer#render} does (each part's offset, rotation
 * point and turns, Z then Y then X, its boxes, then its children) and hands over each face's corners, with the face's
 * outward direction, from its boxes' faces ({@code ModelBox.quadList}, read by reflection). Where that can't be read,
 * {@link #isAvailable()} is false and no apparition is drawn.
 * <p>
 * The model is the game's own {@link ModelVillager}, posed as {@code ModelVillager.setRotationAngles} poses it standing
 * still (the arms folded), with the head turned as the apparition looks. Placed as the game places a living thing's
 * model, as 26.x's renderer does: turned to its body's heading, flipped, and up the model's own height.
 */
final class ApparitionModel {

    /**
     * Takes each corner, four to a face, in the order the game draws them: where it is from the camera, in blocks, its
     * texture coordinates (0 to 1 over the texture), and the face's outward direction, from the camera's axes
     */
    @FunctionalInterface
    interface Corners {
        void corner(float x, float y, float z, float u, float v, float nx, float ny, float nz);
    }

    // As the game places a living thing's model: up the model's own height, flipped; the model's units
    private static final float MODEL_OFFSET = 1.501F;
    private static final float SCALE = 0.0625F;

    @Nullable
    private static final Field QUADS = quadsField();

    private final ModelVillager model = new ModelVillager(0F);
    private final ModelRenderer[] parts = {this.model.villagerHead, this.model.villagerBody,
            this.model.rightVillagerLeg, this.model.leftVillagerLeg, this.model.villagerArms};
    // The transform: a turn (3 by 3, by rows) and where it puts the origin, a few deep
    private final float[][] stack = new float[4][12];
    private int depth;

    ApparitionModel() {
        // Standing still, as ModelVillager.setRotationAngles leaves it with no walking
        this.model.villagerArms.rotationPointY = 3F;
        this.model.villagerArms.rotationPointZ = -1F;
        this.model.villagerArms.rotateAngleX = -0.75F;
    }

    @Nullable
    private static Field quadsField() {
        // By its name here and in the game (Forge's ReflectionHelper needs the game loaded, which the tests haven't)
        for (var name : new String[]{"quadList", "field_78254_i"}) {
            try {
                var field = ModelBox.class.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException | SecurityException ignored) {
            }
        }
        return null;
    }

    /**
     * Whether its faces can be read
     */
    static boolean isAvailable() {
        return QUADS != null;
    }

    /**
     * Hands over the corners of an apparition standing at a place, from the camera, turned to a heading with its head
     * turned and tipped
     *
     * @param bodyYaw   the game's yaw of its body, in degrees
     * @param headYaw   its head's turn from its body, in degrees
     * @param headPitch its head's tip, in degrees: up is negative
     */
    void write(float x, float y, float z, float bodyYaw, float headYaw, float headPitch, Corners out) {
        if (QUADS == null)
            return;
        this.model.villagerHead.rotateAngleY = headYaw * Mth.DEG_TO_RAD;
        this.model.villagerHead.rotateAngleX = headPitch * Mth.DEG_TO_RAD;
        this.depth = 0;
        var m = this.stack[0];
        identity(m);
        translate(m, x, y, z);
        rotateY(m, (180F - bodyYaw) * Mth.DEG_TO_RAD);
        // Flipped on x and y: a half turn about z
        for (int row = 0; row < 3; row++) {
            m[row * 3] = -m[row * 3];
            m[row * 3 + 1] = -m[row * 3 + 1];
        }
        translate(m, 0F, -MODEL_OFFSET, 0F);
        for (var part : this.parts)
            this.part(part, out);
    }

    // A part as ModelRenderer.render draws it: from where the transform is now, its children after its boxes
    private void part(ModelRenderer part, Corners out) {
        if (part.isHidden || !part.showModel)
            return;
        var m = this.push();
        translate(m, part.offsetX, part.offsetY, part.offsetZ);
        translate(m, part.rotationPointX * SCALE, part.rotationPointY * SCALE, part.rotationPointZ * SCALE);
        if (part.rotateAngleZ != 0F)
            rotateZ(m, part.rotateAngleZ);
        if (part.rotateAngleY != 0F)
            rotateY(m, part.rotateAngleY);
        if (part.rotateAngleX != 0F)
            rotateX(m, part.rotateAngleX);
        for (var box : part.cubeList)
            this.box(m, box, out);
        if (part.childModels != null)
            for (var child : part.childModels)
                this.part(child, out);
        this.depth--;
    }

    private void box(float[] m, ModelBox box, Corners out) {
        TexturedQuad[] quads;
        try {
            quads = (TexturedQuad[]) QUADS.get(box);
        } catch (IllegalAccessException e) {
            return;
        }
        float cx = (box.posX1 + box.posX2) * 0.5F, cy = (box.posY1 + box.posY2) * 0.5F, cz = (box.posZ1 + box.posZ2) * 0.5F;
        for (var quad : quads) {
            var v = quad.vertexPositions;
            // The face's direction, as TexturedQuad.draw works it out, turned outward from the box's middle: a mirrored
            // box's faces are turned around, and the game flips its direction back with a flag of its own
            double ax = v[1].vector3D.x - v[0].vector3D.x, ay = v[1].vector3D.y - v[0].vector3D.y, az = v[1].vector3D.z - v[0].vector3D.z;
            double bx = v[1].vector3D.x - v[2].vector3D.x, by = v[1].vector3D.y - v[2].vector3D.y, bz = v[1].vector3D.z - v[2].vector3D.z;
            double nx = by * az - bz * ay, ny = bz * ax - bx * az, nz = bx * ay - by * ax;
            double mx = 0D, my = 0D, mz = 0D;
            for (int i = 0; i < 4; i++) {
                mx += v[i].vector3D.x;
                my += v[i].vector3D.y;
                mz += v[i].vector3D.z;
            }
            if (nx * (mx * 0.25D - cx) + ny * (my * 0.25D - cy) + nz * (mz * 0.25D - cz) < 0D) {
                nx = -nx;
                ny = -ny;
                nz = -nz;
            }
            double length = Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (length < 1e-9D)
                continue;
            float fx = (float) (nx / length), fy = (float) (ny / length), fz = (float) (nz / length);
            float tx = m[0] * fx + m[1] * fy + m[2] * fz;
            float ty = m[3] * fx + m[4] * fy + m[5] * fz;
            float tz = m[6] * fx + m[7] * fy + m[8] * fz;
            for (int i = 0; i < 4; i++) {
                float px = (float) v[i].vector3D.x * SCALE, py = (float) v[i].vector3D.y * SCALE, pz = (float) v[i].vector3D.z * SCALE;
                out.corner(m[0] * px + m[1] * py + m[2] * pz + m[9],
                        m[3] * px + m[4] * py + m[5] * pz + m[10],
                        m[6] * px + m[7] * py + m[8] * pz + m[11],
                        v[i].texturePositionX, v[i].texturePositionY, tx, ty, tz);
            }
        }
    }

    // A copy of the transform now, one deeper
    private float[] push() {
        var from = this.stack[this.depth];
        var to = this.stack[++this.depth];
        System.arraycopy(from, 0, to, 0, 12);
        return to;
    }

    private static void identity(float[] m) {
        java.util.Arrays.fill(m, 0F);
        m[0] = m[4] = m[8] = 1F;
    }

    // Moves the origin by a step in the transform's own axes
    private static void translate(float[] m, float x, float y, float z) {
        m[9] += m[0] * x + m[1] * y + m[2] * z;
        m[10] += m[3] * x + m[4] * y + m[5] * z;
        m[11] += m[6] * x + m[7] * y + m[8] * z;
    }

    // Turns about the transform's own axes, right-handed, as GlStateManager.rotate does
    private static void rotateX(float[] m, float radians) {
        float c = Mth.cos(radians), s = Mth.sin(radians);
        for (int row = 0; row < 3; row++) {
            float b = m[row * 3 + 1], d = m[row * 3 + 2];
            m[row * 3 + 1] = b * c + d * s;
            m[row * 3 + 2] = d * c - b * s;
        }
    }

    private static void rotateY(float[] m, float radians) {
        float c = Mth.cos(radians), s = Mth.sin(radians);
        for (int row = 0; row < 3; row++) {
            float a = m[row * 3], d = m[row * 3 + 2];
            m[row * 3] = a * c - d * s;
            m[row * 3 + 2] = a * s + d * c;
        }
    }

    private static void rotateZ(float[] m, float radians) {
        float c = Mth.cos(radians), s = Mth.sin(radians);
        for (int row = 0; row < 3; row++) {
            float a = m[row * 3], b = m[row * 3 + 1];
            m[row * 3] = a * c + b * s;
            m[row * 3 + 1] = b * c - a * s;
        }
    }
}
