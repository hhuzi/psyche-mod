package com.huazi.psyche.client;

import java.util.ArrayList;
import java.util.List;

import com.huazi.psyche.api.Emotion;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/**
 * 心境面板：按 J 打开。
 *
 * 总览页显示精神健康值、六维情绪、患病列表；
 * 点任意一条疾病进入详情页，显示大类、阶段、严重度、疾病描述与该病的治疗方式。
 *
 * 之所以用面板而不是"直接点 HUD"：游戏内鼠标是被准星锁定的，
 * HUD 上的按钮点不到，这是原版 HUD 的输入限制。
 */
public class PsycheScreen extends Screen {
	private static final int PANEL_W = 340;
	private static final int PANEL_H = 356;
	private static final int MAX_ROWS = 6;
	private static final int MAX_DRUG_ROWS = 4;

	private final List<int[]> rowRects = new ArrayList<>();
	private final List<ClientState.DiseaseView> rowViews = new ArrayList<>();
	private ClientState.DiseaseView selected;
	private int scroll;

	public PsycheScreen() {
		super(Text.translatable("psyche.screen.title"));
	}

	@Override
	public void render(DrawContext context, int mouseX, int mouseY, float delta) {
		this.renderBackground(context);

		int px = (this.width - PANEL_W) / 2;
		int py = (this.height - PANEL_H) / 2;
		context.fill(px, py, px + PANEL_W, py + PANEL_H, 0xE8101418);
		context.drawBorder(px, py, PANEL_W, PANEL_H, 0xFF3C4E60);

		if (selected != null) {
			renderDetail(context, px, py);
			return;
		}
		renderOverview(context, px, py, mouseX, mouseY);
	}

	// ------------------------------------------------------------ 总览

	private void renderOverview(DrawContext context, int px, int py, int mouseX, int mouseY) {
		rowRects.clear();
		rowViews.clear();

		context.drawCenteredTextWithShadow(this.textRenderer,
				Text.translatable("psyche.screen.title").formatted(Formatting.AQUA),
				this.width / 2, py + 12, 0xFFFFFF);

		// 精神健康值
		float mental = ClientState.mentalHealth;
		String mentalLine = "心境 " + Math.round(mental) + " / 100";
		context.drawTextWithShadow(this.textRenderer, Text.literal(mentalLine), px + 16, py + 32, 0xFFFFFF);
		String deathLine = "死亡 " + ClientState.deathCount + " 次";
		int deathWidth = this.textRenderer.getWidth(deathLine);
		context.drawTextWithShadow(this.textRenderer, Text.literal(deathLine),
				px + PANEL_W - 16 - deathWidth, py + 32,
				ClientState.deathCount >= 5 ? 0xFFE0A040 : 0xFF9AA4AE);
		int barLeft = px + 16;
		int barRight = px + PANEL_W - 16;
		int barY = py + 46;
		context.fill(barLeft, barY, barRight, barY + 8, 0xFF20262E);
		float ratio = Math.max(0.0f, Math.min(1.0f, mental / 100.0f));
		context.fill(barLeft, barY, barLeft + (int) ((barRight - barLeft) * ratio), barY + 8, mentalColor(ratio));

		// 六维情绪：两列三行
		context.drawTextWithShadow(this.textRenderer,
				Text.translatable("psyche.screen.emotions").formatted(Formatting.GRAY), px + 16, py + 64, 0xAAAAAA);
		int colWidth = (PANEL_W - 32) / 2;
		int index = 0;
		for (Emotion emotion : Emotion.values()) {
			int col = index % 2;
			int row = index / 2;
			int cx = px + 16 + col * colWidth;
			int cy = py + 78 + row * 14;
			float value = ClientState.emotions.getOrDefault(emotion, 0.0f);
			Text label = Text.translatable(emotion.getTranslationKey());
			context.drawTextWithShadow(this.textRenderer, label, cx, cy, 0xCCCCCC);
			int emoBarLeft = cx + 40;
			int emoBarRight = cx + colWidth - 12;
			context.fill(emoBarLeft, cy + 2, emoBarRight, cy + 8, 0xFF20262E);
			int emoWidth = (int) ((emoBarRight - emoBarLeft) * Math.min(1.0f, value / 100.0f));
			context.fill(emoBarLeft, cy + 2, emoBarLeft + emoWidth, cy + 8,
					emotion.getValence() >= 0 ? 0xFF6FCB7F : 0xFFCB6F6F);
			index++;
		}

		// 疾病列表
		context.drawTextWithShadow(this.textRenderer,
				Text.translatable("psyche.screen.diseases").formatted(Formatting.GRAY), px + 16, py + 128, 0xAAAAAA);
		if (ClientState.undetectedCount > 0) {
			String hint = "另有 " + ClientState.undetectedCount + " 项未确诊 · 用手机检查";
			context.drawTextWithShadow(this.textRenderer, Text.literal(hint).formatted(Formatting.YELLOW),
					px + PANEL_W - 16 - this.textRenderer.getWidth(hint), py + 128, 0xFFFFFF);
		}

		int rowY = py + 142;
		int shown = 0;
		List<ClientState.DiseaseView> all = ClientState.diseases;
		int start = Math.min(Math.max(0, scroll), Math.max(0, all.size() - MAX_ROWS));
		for (int i = start; i < all.size(); i++) {
			ClientState.DiseaseView view = all.get(i);
			if (shown >= MAX_ROWS) {
				context.drawTextWithShadow(this.textRenderer,
						Text.literal("……还有 " + (all.size() - i) + " 种（滚轮翻页）"), px + 26, rowY, 0x888888);
				break;
			}
			int x1 = px + 16;
			int x2 = px + PANEL_W - 16;
			boolean hover = mouseX >= x1 && mouseX <= x2 && mouseY >= rowY - 2 && mouseY <= rowY + 12;
			context.fill(x1, rowY - 2, x2, rowY + 12, hover ? 0x40FFFFFF : 0x20FFFFFF);

			// 类别色块
			int dot = view.organic() ? 0xFF9C6BFF : 0xFF4FB3D9;
			context.fill(x1 + 4, rowY + 2, x1 + 8, rowY + 10, dot);

			Text name = displayName(view.name());
			context.drawTextWithShadow(this.textRenderer, name, x1 + 14, rowY, 0xFFFFFF);
			String right = "阶段 " + (view.stage() + 1) + "/" + view.maxStage()
					+ "  " + Math.round(view.severity() * 100) + "%";
			int rightWidth = this.textRenderer.getWidth(right);
			context.drawTextWithShadow(this.textRenderer, Text.literal(right),
					x2 - 6 - rightWidth, rowY, 0xCCCCCC);

			rowRects.add(new int[]{x1, rowY - 2, x2, rowY + 12});
			rowViews.add(view);
			rowY += 16;
			shown++;
		}
		if (ClientState.diseases.isEmpty()) {
			context.drawTextWithShadow(this.textRenderer,
					Text.translatable("psyche.screen.no_disease"), px + 26, rowY, 0x888888);
		}

		renderDrugs(context, px, py);

		context.drawCenteredTextWithShadow(this.textRenderer,
				Text.translatable("psyche.screen.hint").formatted(Formatting.DARK_GRAY),
				this.width / 2, py + PANEL_H - 16, 0x777777);
	}

	// ------------------------------------------------------------ 正在服用

	/**
	 * 底部"正在服用"一栏。药效期内再吃一片会叠剂量，玩家不看物品栏根本记不住，
	 * 所以这里把药名、剂数、剩余时间都摆出来；剂数 ≥2 标红，顺手给一句劝阻。
	 */
	private void renderDrugs(DrawContext context, int px, int py) {
		int headY = py + 248;
		context.drawTextWithShadow(this.textRenderer,
				Text.translatable("psyche.screen.drugs").formatted(Formatting.GRAY), px + 16, headY, 0xAAAAAA);
		if (ClientState.drugs.isEmpty()) {
			context.drawTextWithShadow(this.textRenderer,
					Text.translatable("psyche.screen.no_drug"), px + 16, headY + 14, 0x888888);
			return;
		}

		int rowY = headY + 14;
		int shown = 0;
		for (ClientState.DrugView drug : ClientState.drugs) {
			if (shown >= MAX_DRUG_ROWS) {
				context.drawTextWithShadow(this.textRenderer,
						Text.literal("……还有 " + (ClientState.drugs.size() - shown) + " 种"), px + 26, rowY, 0x888888);
				break;
			}
			boolean over = drug.dose() >= 2;
			int color = over ? 0xFFE0725A : 0xFFCCCCCC;
			String left = drug.name() + (over ? "　×" + drug.dose() + " 剂（过量）" : "");
			context.drawTextWithShadow(this.textRenderer, Text.literal(left), px + 16, rowY, color);

			String right = timeLeft(drug.remaining()) + " / " + timeLeft(drug.total());
			int rightWidth = this.textRenderer.getWidth(right);
			context.drawTextWithShadow(this.textRenderer, Text.literal(right),
					px + PANEL_W - 16 - rightWidth, rowY, 0xFF9AA4AE);
			rowY += 11;
			shown++;
		}

		boolean anyOver = ClientState.drugs.stream().anyMatch(d -> d.dose() >= 2);
		context.drawTextWithShadow(this.textRenderer,
				Text.translatable(anyOver ? "psyche.screen.drug_over" : "psyche.screen.drug_hint")
						.formatted(anyOver ? Formatting.RED : Formatting.DARK_GRAY),
				px + 16, py + PANEL_H - 30, 0xFFFFFF);
	}

	/** tick → "2时13分" / "47分" / "38秒" 这种给人看的写法 */
	private static String timeLeft(long ticks) {
		long seconds = Math.max(0, ticks) / 20;
		if (seconds < 60) {
			return seconds + "秒";
		}
		long minutes = seconds / 60;
		long restSeconds = seconds % 60;
		if (minutes < 60) {
			return restSeconds == 0 ? minutes + "分" : minutes + "分" + restSeconds + "秒";
		}
		long hours = minutes / 60;
		long restMinutes = minutes % 60;
		return restMinutes == 0 ? hours + "时" : hours + "时" + restMinutes + "分";
	}

	// ------------------------------------------------------------ 详情

	private void renderDetail(DrawContext context, int px, int py) {
		ClientState.DiseaseView view = selected;
		context.drawCenteredTextWithShadow(this.textRenderer, displayName(view.name()),
				this.width / 2, py + 14, 0xFFFFFF);

		Text category = Text.translatable(view.categoryKey());
		context.drawCenteredTextWithShadow(this.textRenderer,
				category.copy().formatted(view.organic() ? Formatting.LIGHT_PURPLE : Formatting.AQUA),
				this.width / 2, py + 30, 0xCCCCCC);

		String stat = "阶段 " + (view.stage() + 1) + "/" + view.maxStage()
				+ "　严重度 " + Math.round(view.severity() * 100) + "%";
		context.drawCenteredTextWithShadow(this.textRenderer, Text.literal(stat),
				this.width / 2, py + 46, 0xBBBBBB);

		// 描述
		String description = view.description() == null || view.description().isEmpty()
				? "（这条疾病没有写描述）" : view.description();
		int textWidth = PANEL_W - 40;
		List<OrderedText> lines = this.textRenderer.wrapLines(Text.literal(description), textWidth);
		int lineY = py + 68;
		for (OrderedText line : lines) {
			context.drawTextWithShadow(this.textRenderer, line, px + 20, lineY, 0xDDDDDD);
			lineY += 12;
		}

		// 治疗方式
		lineY += 8;
		context.drawTextWithShadow(this.textRenderer,
				Text.translatable("psyche.screen.treatments").formatted(Formatting.GRAY), px + 20, lineY, 0xAAAAAA);
		lineY += 14;
		String treatments = view.treatments();
		if (treatments == null || treatments.isEmpty()) {
			context.drawTextWithShadow(this.textRenderer, Text.literal("（暂无）"), px + 26, lineY, 0x999999);
		} else {
			StringBuilder line = new StringBuilder();
			for (String path : treatments.split(",")) {
				if (line.length() > 0) {
					line.append("　");
				}
				line.append(Text.translatable("psyche.treatment." + path).getString());
			}
			context.drawTextWithShadow(this.textRenderer, Text.literal(line.toString()), px + 26, lineY, 0xDDDDDD);
		}

		context.drawCenteredTextWithShadow(this.textRenderer,
				Text.translatable("psyche.screen.back").formatted(Formatting.DARK_GRAY),
				this.width / 2, py + PANEL_H - 16, 0x777777);
	}

	// ------------------------------------------------------------ 交互

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (selected != null) {
			selected = null;
			return true;
		}
		for (int i = 0; i < rowRects.size(); i++) {
			int[] r = rowRects.get(i);
			if (mouseX >= r[0] && mouseX <= r[2] && mouseY >= r[1] && mouseY <= r[3]) {
				selected = rowViews.get(i);
				return true;
			}
		}
		return super.mouseClicked(mouseX, mouseY, button);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
		if (selected == null && ClientState.diseases.size() > MAX_ROWS) {
			int max = ClientState.diseases.size() - MAX_ROWS;
			scroll = Math.max(0, Math.min(max, scroll - (int) Math.signum(amount)));
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, amount);
	}

	@Override
	public boolean shouldPause() {
		return false;
	}

	private static int mentalColor(float ratio) {
		if (ratio > 0.6f) {
			return 0xFF4FD17A;
		}
		if (ratio > 0.35f) {
			return 0xFFE0C040;
		}
		return 0xFFE05A5A;
	}

	/** 疾病名：带点号视为翻译键，否则按字面量显示（数据包里可以随便写中文） */
	private static Text displayName(String raw) {
		if (raw == null || raw.isEmpty()) {
			return Text.literal("未知疾病");
		}
		return raw.contains(".") ? Text.translatable(raw) : Text.literal(raw);
	}
}
