package com.great.greatmod;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;

/** Poses especiales por habilidad (solo cliente). t = progreso 0..1 de la animacion. */
public class GreatAnim {
    public static final int PUNCH = 1, CLEAVE = 2, AURA = 3, UNCUT = 4, BEAR = 5,
            BEHEAD = 6, BLOW = 7, CHARGE = 8, RELEASE = 9, GUARD = 10, BURNER = 11, DASH = 12;

    private static float lerp(float a, float b, float t) { return a + (b - a) * t; }
    private static float seg(float t, float a, float b) { float x = (t - a) / (b - a); return x < 0 ? 0 : (x > 1 ? 1 : x); }
    private static float ease(float x) { return x * x * (3 - 2 * x); }

    /** Mezcla la pose actual con la objetivo (w = peso 0..1). */
    private static void pose(ModelPart p, float x, float y, float z, float w) {
        p.xRot = lerp(p.xRot, x, w);
        p.yRot = lerp(p.yRot, y, w);
        p.zRot = lerp(p.zRot, z, w);
    }

    public static void apply(PlayerModel<?> m, int anim, float t) {
        switch (anim) {
            case PUNCH: {   // levanta el brazo atras/arriba y golpea el aire al frente
                float a = ease(seg(t, 0f, 0.35f)), s = ease(seg(t, 0.35f, 0.5f)), w = 1 - ease(seg(t, 0.78f, 1f));
                float twist = lerp(lerp(0f, 0.5f, a), -0.35f, s);
                pose(m.body, 0.1f * s, twist, 0f, w);
                pose(m.rightArm, lerp(lerp(0f, -2.9f, a), -1.5708f, s), twist * 0.5f, lerp(0.25f, 0f, s), w);
                pose(m.leftArm, -0.9f, 0.6f, 0f, w);
                pose(m.rightLeg, lerp(0f, -0.55f, s), 0f, 0f, w);
                pose(m.leftLeg, lerp(0f, 0.5f, s), 0f, 0f, w);
                break;
            }
            case CLEAVE: {  // espadon a dos manos: alza y barre en horizontal
                float a = ease(seg(t, 0f, 0.3f)), s = ease(seg(t, 0.3f, 0.55f)), w = 1 - ease(seg(t, 0.8f, 1f));
                float sweep = lerp(lerp(0f, 1.1f, a), -1.1f, s);
                float ax = lerp(lerp(0f, -2.4f, a), -1.5708f, s);
                pose(m.body, 0f, sweep * 0.8f, 0f, w);
                pose(m.rightArm, ax, sweep, lerp(0.3f, 0f, s), w);
                pose(m.leftArm, ax, sweep, lerp(-0.3f, 0f, s), w);
                pose(m.rightLeg, -0.3f, 0f, 0.2f, w);
                pose(m.leftLeg, 0.3f, 0f, -0.2f, w);
                break;
            }
            case AURA: {    // tajo vertical de arriba hacia abajo
                float a = ease(seg(t, 0f, 0.35f)), s = ease(seg(t, 0.35f, 0.5f)), w = 1 - ease(seg(t, 0.8f, 1f));
                float ax = lerp(lerp(0f, -3.0f, a), -0.3f, s);
                pose(m.body, lerp(-0.15f * a, 0.35f, s), 0f, 0f, w);
                pose(m.rightArm, ax, 0f, 0.1f, w);
                pose(m.leftArm, ax + 0.2f, 0f, -0.1f, w);
                break;
            }
            case UNCUT: {   // desenvaine horizontal (iaido)
                float a = ease(seg(t, 0f, 0.4f)), s = ease(seg(t, 0.4f, 0.55f)), w = 1 - ease(seg(t, 0.8f, 1f));
                float yaw = lerp(lerp(0f, -1.0f, a), 1.2f, s);
                pose(m.body, 0.15f, lerp(lerp(0f, 0.7f, a), -0.7f, s), 0f, w);
                pose(m.rightArm, -1.5708f, yaw, 0f, w);
                pose(m.leftArm, -0.6f, 0.8f, 0f, w);
                pose(m.rightLeg, -0.5f, 0f, 0f, w);
                pose(m.leftLeg, 0.4f, 0f, 0f, w);
                break;
            }
            case BEAR: {    // ambos brazos al cielo y tajo que parte la tierra
                float a = ease(seg(t, 0f, 0.65f)), s = ease(seg(t, 0.65f, 0.8f)), w = 1 - ease(seg(t, 0.92f, 1f));
                float ax = lerp(lerp(0f, -3.1f, a), -0.4f, s);
                pose(m.body, lerp(lerp(0f, -0.25f, a), 0.5f, s), 0f, 0f, w);
                pose(m.head, lerp(lerp(0f, -0.3f, a), 0.2f, s), 0f, 0f, w);
                pose(m.rightArm, ax, 0f, 0.15f, w);
                pose(m.leftArm, ax, 0f, -0.15f, w);
                pose(m.rightLeg, -0.35f, 0f, 0.25f, w);
                pose(m.leftLeg, 0.35f, 0f, -0.25f, w);
                break;
            }
            case BEHEAD: {  // se agacha y se lanza
                float a = ease(seg(t, 0f, 0.3f)), s = ease(seg(t, 0.3f, 0.5f)), w = 1 - ease(seg(t, 0.75f, 1f));
                pose(m.body, lerp(lerp(0f, 0.5f, a), 0.8f, s), 0f, 0f, w);
                pose(m.rightArm, lerp(lerp(0f, 0.9f, a), -1.5f, s), 0f, 0f, w);
                pose(m.leftArm, lerp(lerp(0f, 0.9f, a), -1.5f, s), 0f, 0f, w);
                pose(m.rightLeg, lerp(lerp(0f, -0.9f, a), -1.2f, s), 0f, 0f, w);
                pose(m.leftLeg, lerp(lerp(0f, -0.5f, a), 0.8f, s), 0f, 0f, w);
                break;
            }
            case BLOW: {    // inhala hacia atras y sopla
                float a = ease(seg(t, 0f, 0.5f)), s = ease(seg(t, 0.5f, 0.68f)), w = 1 - ease(seg(t, 0.85f, 1f));
                pose(m.body, lerp(lerp(0f, -0.25f, a), 0.4f, s), 0f, 0f, w);
                pose(m.head, lerp(lerp(0f, -0.4f, a), 0.3f, s), 0f, 0f, w);
                pose(m.rightArm, 0f, 0f, lerp(lerp(0f, 0.6f, a), 1.0f, s), w);
                pose(m.leftArm, 0f, 0f, lerp(lerp(0f, -0.6f, a), -1.0f, s), w);
                break;
            }
            case CHARGE: {  // manos juntas al frente sosteniendo la estrella
                float tr = (float) Math.sin(t * 60f) * 0.015f * t;
                pose(m.body, 0.05f, 0f, 0f, 1f);
                pose(m.head, -0.2f, 0f, 0f, 1f);
                pose(m.rightArm, -1.35f + tr, -0.45f, 0.05f, 1f);
                pose(m.leftArm, -1.35f - tr, 0.45f, -0.05f, 1f);
                pose(m.rightLeg, -0.2f, 0f, 0.3f, 1f);
                pose(m.leftLeg, -0.2f, 0f, -0.3f, 1f);
                break;
            }
            case RELEASE: { // empuja la estrella hacia adelante con todo el cuerpo
                float s = ease(seg(t, 0f, 0.2f)), w = 1 - ease(seg(t, 0.8f, 1f));
                pose(m.body, lerp(0.05f, 0.3f, s), 0f, 0f, w);
                pose(m.head, lerp(-0.2f, 0.1f, s), 0f, 0f, w);
                pose(m.rightArm, -1.5708f, lerp(-0.45f, 0f, s), 0f, w);
                pose(m.leftArm, -1.5708f, lerp(0.45f, 0f, s), 0f, w);
                pose(m.rightLeg, lerp(-0.2f, -0.7f, s), 0f, 0.2f, w);
                pose(m.leftLeg, lerp(-0.2f, 0.5f, s), 0f, -0.2f, w);
                break;
            }
            case GUARD: {   // espadon al frente, guardia alta
                pose(m.body, 0.05f, 0.15f, 0f, 1f);
                pose(m.rightArm, -1.15f, -0.35f, 0.1f, 1f);
                pose(m.leftArm, -1.0f, 0.55f, -0.1f, 1f);
                pose(m.rightLeg, -0.3f, 0f, 0.15f, 1f);
                pose(m.leftLeg, 0.3f, 0f, -0.15f, 1f);
                break;
            }
            case BURNER: {  // abre los brazos para pedir prestada la fuerza y luego cierra los punos
                float a = ease(seg(t, 0f, 0.5f)), s = ease(seg(t, 0.5f, 0.75f)), w = 1 - ease(seg(t, 0.9f, 1f));
                pose(m.body, lerp(lerp(0f, -0.2f, a), 0.2f, s), 0f, 0f, w);
                pose(m.head, lerp(lerp(0f, -0.5f, a), 0.1f, s), 0f, 0f, w);
                pose(m.rightArm, lerp(0f, -0.7f, s), 0f, lerp(lerp(0f, 1.5f, a), 0.3f, s), w);
                pose(m.leftArm, lerp(0f, -0.7f, s), 0f, lerp(lerp(0f, -1.5f, a), -0.3f, s), w);
                pose(m.rightLeg, 0f, 0f, 0.3f * a, w);
                pose(m.leftLeg, 0f, 0f, -0.3f * a, w);
                break;
            }
            case DASH: {    // se inclina hacia adelante al impulsarse
                float w = 1 - ease(seg(t, 0.6f, 1f));
                pose(m.body, 0.6f, 0f, 0f, w);
                pose(m.rightArm, 0.9f, 0f, 0.2f, w);
                pose(m.leftArm, 0.9f, 0f, -0.2f, w);
                pose(m.rightLeg, 0.7f, 0f, 0f, w);
                pose(m.leftLeg, -0.5f, 0f, 0f, w);
                break;
            }
            default: break;
        }
        // las capas exteriores (mangas, pantalon, chaqueta, sombrero) siguen a las partes base
        m.leftSleeve.copyFrom(m.leftArm);
        m.rightSleeve.copyFrom(m.rightArm);
        m.leftPants.copyFrom(m.leftLeg);
        m.rightPants.copyFrom(m.rightLeg);
        m.jacket.copyFrom(m.body);
        m.hat.copyFrom(m.head);
    }

    /** Intensidad del temblor de camara (en grados aprox.). */
    public static float shake(int anim, float t) {
        switch (anim) {
            case PUNCH: return t < 0.35f ? 0f : 1.2f * (1 - seg(t, 0.35f, 0.8f));
            case CLEAVE: return t < 0.3f ? 0f : 1.0f * (1 - seg(t, 0.3f, 0.8f));
            case AURA: return t < 0.35f ? 0f : 0.8f * (1 - seg(t, 0.35f, 0.8f));
            case UNCUT: return t < 0.4f ? 0f : 0.8f * (1 - seg(t, 0.4f, 0.8f));
            case BEAR: return t < 0.65f ? 0f : 3.0f * (1 - seg(t, 0.65f, 1f));
            case BEHEAD: return t < 0.3f ? 0f : 1.5f * (1 - seg(t, 0.3f, 0.8f));
            case BLOW: return (t > 0.5f && t < 0.85f) ? 1.0f : 0f;
            case CHARGE: return 0.1f + 1.0f * t;
            case RELEASE: return 4.0f * (1 - t);
            case BURNER: return t < 0.5f ? 0f : 1.5f * (1 - seg(t, 0.5f, 1f));
            case DASH: return 1.0f * (1 - t);
            default: return 0f;
        }
    }
}
