# 开发 API：给其他 Mod 用的扩展点

包名 `com.huazi.psyche.api`，入口统一走 `PsycheApi`。
`build.gradle` 里加依赖即可（发布到 maven 之前可以先直接把本仓库作为 includeBuild / 复制源码）。

---

## 1. 读写精神状态

```java
import com.huazi.psyche.api.*;

// 取状态（可能为 null：实体未被模拟过）
MentalState state = PsycheApi.state(entity);
if (state != null) {
    float hp = state.getMentalHealth();          // 0~100
    float sad = state.getEmotion(Emotion.SADNESS);
}

// 改数值（会自动触发事件、标记存档脏数据）
PsycheApi.addMentalHealth(player, -3.0f);
PsycheApi.addEmotion(player, Emotion.CALM, 10.0f);

// 手动上病 / 治病
PsycheApi.afflict(entity, new Identifier("psyche", "delirium"));
PsycheApi.cure(entity, new Identifier("psyche", "delirium"));
```

## 2. 监听生命周期

```java
PsycheApi.MENTAL_HEALTH_CHANGED.register((entity, state, oldValue, newValue) -> {
    if (newValue < 20.0f && oldValue >= 20.0f) {
        entity.sendMessage(Text.literal("你感觉自己快要撑不住了。"));
    }
});

PsycheApi.DISEASE_ONSET.register((entity, state, def, active) -> { /* 发病 */ });
PsycheApi.DISEASE_CURED.register((entity, state, def, active) -> { /* 痊愈 */ });
PsycheApi.STAGE_CHANGED.register((entity, state, def, active) -> { /* 阶段推进 */ });
```

## 3. 注册疾病（代码方式）

数据包 JSON 覆盖不到的情况（需要自定义逻辑）才走代码：

```java
PsycheApi.registry().register(new DiseaseDefinition(
        new Identifier("mymod", "void_madness"),
        DiseaseCategory.PSYCHIATRIC,
        "mymod.disease.void_madness",
        "在虚空附近待太久导致的器质性精神障碍",
        new Applicability(Set.of(), Set.of(), Set.of()),   // 所有生物
        false,                                              // 不需要全部触发
        List.of(new Def(new Identifier("psyche", "flag"),
                json("{\"key\":\"void_exposure\",\"value\":40}"))),
        List.of(new StageDefinition(0, 24000L, -8.0f, 6.0f, List.of(
                new Def(new Identifier("mymod", "void_whispers"), new JsonObject())))),
        List.of(),                                          // 治疗
        Map.of(), false, 0x8844FF));
```

## 4. 注册全新的类型（最常用的扩展点）

### 4.1 新症状

```java
PsycheApi.registerSymptomType(new Identifier("mymod", "screen_shake"), new SymptomType() {
    @Override
    public Identifier getId() { return new Identifier("mymod", "screen_shake"); }

    @Override
    public void apply(DefContext ctx) {
        float strength = ctx.f("strength", 1.0f) * ctx.getIntensity();   // 强度已被病情放大
        // ctx.getEntity() / ctx.getWorld() / ctx.getState() 都在
    }
});
```

注册后，任意数据包就能写 `{ "type": "mymod:screen_shake", "strength": 2 }`。

### 4.2 新触发器

```java
PsycheApi.registerTriggerType(new Identifier("mymod", "in_dimension"), new TriggerType() {
    @Override
    public Identifier getId() { return new Identifier("mymod", "in_dimension"); }

    @Override
    public boolean test(DefContext ctx) {
        Identifier dim = Identifier.tryParse(ctx.s("dimension", "minecraft:the_end"));
        return ctx.getEntity().getWorld().getRegistryKey().getValue().equals(dim);
    }

    // 需要连续满足多少 tick，默认读参数 ticks
    @Override
    public long requiredTicks(DefContext ctx) { return (long) ctx.f("ticks", 600); }
});
```

### 4.3 新治疗手段

```java
PsycheApi.registerTreatmentType(new Identifier("mymod", "music_therapy"), new TreatmentType() {
    @Override
    public Identifier getId() { return new Identifier("mymod", "music_therapy"); }

    @Override
    public float tick(DefContext ctx) {
        // 返回本秒削掉的严重度，per_day / 1200 是通用换算
        boolean playing = /* 你自己判断唱片机在附近 */;
        return playing ? ctx.f("amount_per_day", 2.0f) / 1200.0f : 0.0f;
    }
});
```

## 5. 类型约定的注意事项

- `getId()` 必须和你在数据包里写的 `type` 完全一致（含命名空间）
- 所有每秒执行的方法都会被 try/catch 包住，抛异常只记日志不会崩服，但性能上要注意别每秒做重活
- 触发器会被**所有未患病的生物**每秒评估，务必先做廉价判断再查重的逻辑
- API 目前不保证 `DefContext#getActive()` 非空：触发器阶段它是 `null`

## 6. 线程与侧

- 所有回调都在**服务端主线程**执行
- `PsycheApi.state()` 在客户端会返回 `null`；HUD 数据走 `psyche:state` 自定义通道
