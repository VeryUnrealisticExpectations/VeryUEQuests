package dev.veryue.vuequests.client.util;

import com.mojang.blaze3d.vertex.PoseStack;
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

    public static void renderInset(PoseStack pose, RenderAnimation animation, boolean active, float distance,
                                   long durationMillis, Consumer<Float> render) {
        float inset = animation.value(active ? distance : 0, durationMillis);
        pose.pushPose();
        try {
            pose.translate(inset, 0, 0);
            render.accept(inset);
        } finally {
            pose.popPose();
        }
    }

    public static void renderScaled(PoseStack pose, RenderAnimation animation, boolean active, float activeScale,
                                    long durationMillis, float pivotX, float pivotY, Runnable render) {
        float scale = animation.value(active ? activeScale : 1, durationMillis);
        pose.pushPose();
        try {
            pose.translate(pivotX, pivotY, 0);
            pose.scale(scale, scale, 1);
            pose.translate(-pivotX, -pivotY, 0);
            render.run();
        } finally {
            pose.popPose();
        }
    }
}
