# Changelog

## v2.13
- 新增消消乐训练模式。
- 训练页增加“消消乐”入口。
- 消消乐使用 3×4 明牌配对，英文与中文释义配对成功后消除。
- 答错自动更新错题状态并记录答题事件。

# NeuroLex Native Java v2.11

## v2.11 - Low-key UI Buttons

- Toned down aggressive gradient / saturated buttons.
- Primary actions now use soft blue outline style instead of high-saturation gradient.
- Active bottom navigation uses soft selected state instead of solid blue block.
- Rating default selection uses subtle blue chip with check mark.
- Home task buttons use compact height and softer visual weight.
- Header background changed to a light neutral style to reduce visual pressure.

Previous features from v2.10 remain:
- Java native Android implementation.
- Choice / judgment only training, no spelling input.
- AI similarity group training with contrast list.
- Context / cloze training removed in v2.12.
- Auto pronunciation on pronunciation-enabled questions.
- Collapsible word list in library page.

## v2.12 no-context-training

- Removed context/cloze training mode completely.
- Adaptive training no longer samples context questions.
- Help text and training mode list updated.

## v2.15
- 引入 FSRS 风格复习调度器：每个单词基于稳定性、难度、遗忘曲线和评分动态计算下次复习时间。
- 训练舱按钮改为 4 行 2 列，按钮之间增加间距，降低手机端误触概率。
- 发音逻辑保持手机系统 TTS，不引入在线音频或额外语音依赖。
