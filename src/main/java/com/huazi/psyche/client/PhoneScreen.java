package com.huazi.psyche.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/**
 * 心境手机界面：精神状态 / 检查 / 购药 三页。
 *
 * 按钮全是自己画的矩形 + 命中检测（和心境面板同一套做法），不依赖原版 ButtonWidget，
 * 这样排版能贴着面板走。所有动作都只上报给服务端，余额与价格以服务端为准。
 */
public class PhoneScreen extends Screen {
	private static final int PANEL_W = 360;
	private static final int PANEL_H = 240;
	private static final String[] TABS = {"状态", "检查", "购药"};

	private record Hit(int x1, int y1, int x2, int y2, Runnable onClick) {
		boolean test(double mx, double my) {
			return mx >= x1 && mx <= x2 && my >= y1 && my <= y2;
		}
	}

	private final List<Hit> hits = new ArrayList<>();
	/** 悬停提示：矩形 + 文本 */
	private final List<Object[]> tips = new ArrayList<>();
	private int tab;

	public PhoneScreen() {
		super(Text.translatable("psyche.phone.title"));
	}

	@Override
	public void render(DrawContext context, int mouseX, int mouseY, float delta) {
		this.renderBackground(context);
		hits.clear();
		tips.clear();

		int px = (this.width - PANEL_W) / 2;
		int py = (this.height - PANEL_H) / 2;
		context.fill(px, py, px + PANEL_W, py + PANEL_H, 0xF0101316);
		context.drawBorder(px, py, PANEL_W, PANEL_H, 0xFF3C4E60);

		// 标题条
		context.fill(px, py, px + PANEL_W, py + 22, 0xFF1B2530);
		context.drawTextWithShadow(this.textRenderer, Text.translatable("psyche.phone.title").formatted(Formatting.AQUA),
				px + 10, py + 7, 0xFFFFFF);
		String money = "◇ " + PhoneState.balance;
		context.drawTextWithShadow(this.textRenderer, Text.literal(money),
				px + PANEL_W - 10 - this.textRenderer.getWidth(money), py + 7, 0xFF7FE0A0);

		// 标签页
		int tabW = PANEL_W / TABS.length;
		for (int i = 0; i < TABS.length; i++) {
			int tx1 = px + i * tabW;
			int tx2 = tx1 + tabW;
			boolean active = i == tab;
			boolean hover = mouseX >= tx1 && mouseX < tx2 && mouseY >= py + 22 && mouseY <= py + 40;
			context.fill(tx1, py + 22, tx2, py + 40, active ? 0xFF2A3A4A : hover ? 0xFF222C36 : 0xFF161E26);
			int finalI = i;
			hits.add(new Hit(tx1, py + 22, tx2, py + 40, () -> tab = finalI));
			context.drawCenteredTextWithShadow(this.textRenderer,
					Text.literal(TABS[i]).formatted(active ? Formatting.WHITE : Formatting.GRAY),
					(tx1 + tx2) / 2, py + 28, 0xFFFFFF);
		}

		int contentTop = py + 44;
		int contentBottom = py + PANEL_H - 22;
		switch (tab) {
			case 0 -> renderStatus(context, px, py, contentTop, mouseX, mouseY);
			case 1 -> renderExams(context, px, contentTop, mouseX, mouseY);
			default -> renderShop(context, px, py, contentTop, mouseX, mouseY);
		}

		context.drawCenteredTextWithShadow(this.textRenderer,
				Text.literal("Esc 关闭　·　绿宝石可在「购药」页充值").formatted(Formatting.DARK_GRAY),
				this.width / 2, py + PANEL_H - 16, 0x777777);

		// 最后画 tooltip，保证压在最上层
		if (!tips.isEmpty()) {
			for (Object[] tip : tips) {
				int[] r = (int[]) tip[0];
				if (mouseX >= r[0] && mouseX <= r[2] && mouseY >= r[1] && mouseY <= r[3]) {
					@SuppressWarnings("unchecked")
					List<Text> lines = (List<Text>) tip[1];
					context.drawTooltip(this.textRenderer, lines, mouseX, mouseY);
					break;
				}
			}
		}
	}

	// ------------------------------------------------------------ 状态

	private void renderStatus(DrawContext context, int px, int py, int top, int mouseX, int mouseY) {
		context.drawTextWithShadow(this.textRenderer,
				Text.literal("心境 " + Math.round(ClientState.mentalHealth) + "/100　死亡 " + ClientState.deathCount + " 次"),
				px + 12, top + 2, 0xFFFFFF);

		int y = top + 20;
		if (PhoneState.diseases.isEmpty()) {
			String line = ClientState.undetectedCount > 0
					? "病历还是空的——但你不太对劲（" + ClientState.undetectedCount + " 项异常未查）"
					: "目前没有确诊的精神或心理疾病。";
			context.drawTextWithShadow(this.textRenderer, Text.literal(line), px + 14, y,
					ClientState.undetectedCount > 0 ? 0xFFE0C040 : 0xFF8A939C);
			return;
		}
		for (PhoneState.DiseaseRow row : PhoneState.diseases) {
			int x1 = px + 10;
			int x2 = px + PANEL_W - 10;
			boolean hover = mouseX >= x1 && mouseX <= x2 && mouseY >= y - 2 && mouseY <= y + 12;
			context.fill(x1, y - 2, x2, y + 12, hover ? 0x30FFFFFF : 0x14FFFFFF);
			context.fill(x1 + 3, y + 2, x1 + 7, y + 10, row.organic() ? 0xFF9C6BFF : 0xFF4FB3D9);
			context.drawTextWithShadow(this.textRenderer, displayName(row.name()), x1 + 12, y, 0xFFFFFF);
			String right = "阶段 " + (row.stage() + 1) + "/" + row.maxStage()
					+ "  " + Math.round(row.severity() * 100) + "%";
			context.drawTextWithShadow(this.textRenderer, Text.literal(right),
					x2 - 6 - this.textRenderer.getWidth(right), y, 0xCCCCCC);
			tips.add(new Object[]{new int[]{x1, y - 2, x2, y + 12}, chunk(row.description() == null || row.description().isEmpty()
							? "（无描述）" : row.description())});
			y += 17;
		}
	}

	// ------------------------------------------------------------ 检查

	private void renderExams(DrawContext context, int px, int top, int mouseX, int mouseY) {
		int y = top + 2;
		for (PhoneState.ExamRow row : PhoneState.exams) {
			int x1 = px + 10;
			int x2 = px + PANEL_W - 10;
			boolean hover = mouseX >= x1 && mouseX <= x2 && mouseY >= y - 2 && mouseY <= y + 16;
			context.fill(x1, y - 2, x2, y + 16, hover ? 0x30FFFFFF : 0x14FFFFFF);
			context.drawTextWithShadow(this.textRenderer, Text.translatable(row.nameKey()),
					x1 + 8, y + 2, row.hasTarget() ? 0xFFFFFF : 0xFF8A939C);
			String price = row.cost() <= 0 ? "免费" : row.cost() + " ◇";
			context.drawTextWithShadow(this.textRenderer, Text.literal(price),
					x2 - 8 - this.textRenderer.getWidth(price), y + 2, 0xFF7FE0A0);
			if (row.hasTarget()) {
				context.drawTextWithShadow(this.textRenderer, Text.literal("有可查异常").formatted(Formatting.YELLOW),
						x1 + 8 + 92, y + 2, 0xFFFFFF);
			}
			final String type = row.type();
			hits.add(new Hit(x1, y - 2, x2, y + 16, () -> PhoneState.sendAction("exam", type)));
			y += 22;
		}
		context.drawTextWithShadow(this.textRenderer,
				Text.literal("检查结果会直接写进病历，之后才开得出对应的药。").formatted(Formatting.GRAY),
				px + 12, y + 4, 0x8A939C);
	}

	// ------------------------------------------------------------ 购药

	private void renderShop(DrawContext context, int px, int py, int top, int mouseX, int mouseY) {
		int y = top;
		for (PhoneState.DrugRow row : PhoneState.drugs) {
			int x1 = px + 10;
			int x2 = px + PANEL_W - 10;
			boolean hover = mouseX >= x1 && mouseX <= x2 && mouseY >= y - 2 && mouseY <= y + 14;
			context.fill(x1, y - 2, x2, y + 14, hover && row.unlocked() ? 0x30FFFFFF : 0x14FFFFFF);
			int color = row.unlocked() ? 0xFFFFFFFF : 0xFF7A838C;
			context.drawTextWithShadow(this.textRenderer, displayName(row.nameKey()), x1 + 8, y, color);
			String right = row.unlocked() ? row.price() + " ◇" : "未确诊";
			context.drawTextWithShadow(this.textRenderer, Text.literal(right),
					x2 - 8 - this.textRenderer.getWidth(right), y,
					row.unlocked() ? 0xFF7FE0A0 : 0xFF7A838C);
			if (!row.description().isEmpty()) {
				tips.add(new Object[]{new int[]{x1, y - 2, x2, y + 14},
						chunk(row.description())});
			}
			if (row.unlocked()) {
				final String itemId = row.itemId();
				hits.add(new Hit(x1, y - 2, x2, y + 14, () -> PhoneState.sendAction("buy", itemId)));
			}
			y += 18;
		}

		// 充值按钮
		int bx1 = px + 10;
		int bx2 = px + PANEL_W - 10;
		int by1 = py + PANEL_H - 44;
		boolean hover = mouseX >= bx1 && mouseX <= bx2 && mouseY >= by1 && mouseY <= by1 + 16;
		context.fill(bx1, by1, bx2, by1 + 16, hover ? 0x40FFFFFF : 0x22FFFFFF);
		context.drawCenteredTextWithShadow(this.textRenderer,
				Text.literal("充值：把背包里的绿宝石换进手机"), (bx1 + bx2) / 2, by1 + 4, 0xFFCCCCCC);
		hits.add(new Hit(bx1, by1, bx2, by1 + 16, () -> PhoneState.sendAction("topup", "")));
	}

	// ------------------------------------------------------------ 交互

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		for (Hit hit : hits) {
			if (hit.test(mouseX, mouseY)) {
				hit.onClick().run();
				return true;
			}
		}
		return super.mouseClicked(mouseX, mouseY, button);
	}

	@Override
	public boolean shouldPause() {
		return false;
	}

	private static Text displayName(String raw) {
		if (raw == null || raw.isEmpty()) {
			return Text.literal("未知");
		}
		return raw.contains(".") ? Text.translatable(raw) : Text.literal(raw);
	}

	/** 把长描述切成定长行，喂给多行 tooltip */
	private static List<Text> chunk(String raw) {
		List<Text> lines = new ArrayList<>();
		String text = raw == null ? "" : raw;
		int per = 18;
		for (int i = 0; i < text.length(); i += per) {
			lines.add(Text.literal(text.substring(i, Math.min(text.length(), i + per))));
		}
		if (lines.isEmpty()) {
			lines.add(Text.literal(""));
		}
		return lines;
	}
}
