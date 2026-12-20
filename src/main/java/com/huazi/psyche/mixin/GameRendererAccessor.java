package com.huazi.psyche.mixin;

import net.minecraft.client.render.GameRenderer;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * 把原版 {@code GameRenderer#loadPostProcessor} 暴露出来。
 *
 * 这个方法在 1.20.1 里是包私有的，但"超秘密设置"（Super Secret Settings）当年的
 * 整套后处理滤镜仍然随游戏一起发货，引擎也没变：loadPostProcessor 挂上去之后，
 * GameRenderer 每帧会自动 postProcessor.render()，用完 disablePostProcessor() 摘掉。
 */
@Mixin(GameRenderer.class)
public interface GameRendererAccessor {
	@Invoker("loadPostProcessor")
	void psyche$loadPostProcessor(Identifier id);
}
