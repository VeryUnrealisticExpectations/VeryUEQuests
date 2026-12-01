package dev.veryue.vuequests.client.util;

import org.joml.Matrix3x2fStack;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.function.Consumer;

public class ClientRenderUtil {
    private static final long ITEM_ICON_INTERVAL_MILLIS = 1000;

    public static ItemStack cyclingItemIcon(List<ItemStack> icons, long timeMillis) {
        if (icons.isEmpty()) {
            return ItemStack.EMPTY;
        }
        return icons.get(Math.floorMod(timeMillis / ITEM_ICON_INTERVAL_MILLIS, icons.size()));
    }

    public static void renderInset(Matrix3x2fStack pose, RenderAnimation animation, boolean active, float distance,
                                   long durationMillis, Consumer<Float> render) {
        float inset = animation.value(active ? distance : 0, durationMillis);
        pose.pushMatrix();
        try {
            pose.translate(inset, 0);
            render.accept(inset);
        } finally {
            pose.popMatrix();
        }
    }

    public static void renderScaled(Matrix3x2fStack pose, RenderAnimation animation, boolean active, float activeScale,
                                    long durationMillis, float pivotX, float pivotY, Runnable render) {
        float scale = animation.value(active ? activeScale : 1, durationMillis);
        pose.pushMatrix();
        try {
            pose.translate(pivotX, pivotY);
            pose.scale(scale, scale);
            pose.translate(-pivotX, -pivotY);
            render.run();
        } finally {
            pose.popMatrix();
        }
    }
}
