# 第三方组件与致谢

## Celestria 与 Stellar View（流星视觉设计参考）

- **Celestria**：Martin Prokoph（Motschen）/ TeamMidnightDust；[项目](https://github.com/TeamMidnightDust/Celestria)，[MIT 许可证](https://github.com/TeamMidnightDust/Celestria/blob/a42ffc8593c311357f6e9c94df3124e768a976d3/LICENSE)。查看提交 `a42ffc8593c311357f6e9c94df3124e768a976d3` 的 `ShootingStar`、`ShootingStarRenderer` 和 `ShootingStarPayload`，参考多种外观、大小/倾角变化以及服务端同步参数的设计。
- **Stellar View**：Povstalec；[项目](https://github.com/Povstalec/StellarView)，[MIT 许可证](https://github.com/Povstalec/StellarView/blob/5b4f88de4ccf6a48cfbfae73832facc48e5a0251/LICENSE.txt)。查看提交 `5b4f88de4ccf6a48cfbfae73832facc48e5a0251` 的 `MeteorEffect`，参考带权重的流星类型、分层绘制与随生命周期变化的视觉设计。
- 本项目的 `world/meteor` 与 `client/MeteorParticle` 按 Minecraft 1.21.1 / NeoForge 粒子流程独立实现，没有移植上述项目的源码、天空渲染代码或贴图，两个项目均不是运行依赖。流星贴图由本项目自行生成；随机波次、同夜统一方向与小光痕分叉为本项目新增设计。
- 感谢上述作者。此处保留来源与原许可证以便追溯，不代表原作者参与、背书或维护终界余烬。

以下分别为两项目原版权声明，均适用下列 MIT 许可文本：

```text
MIT License

Copyright (c) 2022 Martin Prokoph
Copyright (c) 2024 Povstalec

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

---

## Enhanced Celestials（月亮事件玩法参考）

- 作者：Corgi Taco（CorgiTaco）及 Enhanced Celestials 贡献者；项目：<https://github.com/CorgiTaco-MC/Enhanced-Celestials>。
- 感谢原作者对血月、丰收之月、蓝月及超级系列月亮事件的玩法设计。本致谢保留在 README 和随 JAR 分发的第三方声明中，不代表原作者参与、背书或维护终界余烬。
- 参考项目代码许可为 LGPL-3.0。本项目依据血月、丰收之月、蓝月及超级月亮的玩法独立实现，未复制其代码、音频、贴图，也未打包其依赖库。
- 终界余烬的月亮事件不需要 Enhanced Celestials、CorgiLib、Data Anchor 或月亮事件附属模组。

---

## Touhou Little Maid（车万女仆）

- 项目名称为 Touhou Little Maid（车万女仆）。
- 作者与维护者包括 tartaric_acid（TartaricAcid，酒石酸菌）及车万女仆贡献者。
- 源码仓库为 <https://github.com/TartaricAcid/TouhouLittleMaid>。
- 本次参考版本为 `1.5.3-neoforge+mc1.21.1`，以项目当前依赖的 `touhou-little-maid-tXG1TkGx-sources.jar` 为代码参考。
- 许可证原文取自上游 `1.21` 分支中声明同一版本号的固定提交 [`773681fb07f154159c8f065e8b3066fb7b7d7a1e`](https://github.com/TartaricAcid/TouhouLittleMaid/tree/773681fb07f154159c8f065e8b3066fb7b7d7a1e)。[上游 LICENSE](https://github.com/TartaricAcid/TouhouLittleMaid/blob/773681fb07f154159c8f065e8b3066fb7b7d7a1e/LICENSE) 对代码部分采用 MIT License。
- 上游原始版权声明为 `Copyright (c) 2019-2024 tartaric_acid, for the code part`。

### 战斗 AI 的参考与适配范围

感谢车万女仆作者与贡献者提供的开源实现。终界余烬的丧尸娘、溺尸娘与人类少女战斗 AI 参考并适配了车万女仆攻击任务的敌我分类、可见目标筛选、目标有效性与活动范围判定、远程追击，以及持枪瞄准、走位和换弹处理方式。相关流程在本项目的 Goal AI 中重新组织，并加入少女的营地守卫、主人保护、武器切换、射界检查与不可达目标退避逻辑。

主要参考文件位于上游 `com/github/tartaricacid/touhoulittlemaid/` 目录下。

- `api/task/IAttackTask.java` 和 `api/task/IRangedAttackTask.java`
- `entity/misc/DefaultMonsterType.java`
- `entity/task/TaskAttack.java`
- `entity/ai/brain/task/MaidMeleeAttack.java` 和 `entity/ai/brain/task/MaidRangedWalkToTarget.java`
- `compat/gun/common/ai/GunShootTargetTask.java` 和 `compat/gun/common/ai/GunAttackStrafingTask.java`
- `compat/gun/tacz/TacInnerCompat.java`

本项目对应实现位于 `src/main/java/com/emberstar/endbounember/` 目录下。

- `entity/GirlCombatRules.java`
- `entity/ZombieGirlTargetingGoal.java`
- `entity/GirlCombatGoal.java`
- `entity/ZombieGirl.java`、`entity/HumanGirl.java` 和 `entity/DrownedGirl.java` 的战斗接入
- `compat/TaczCompat.java` 的少女持枪战斗接入

上游代码的 MIT 版权与许可声明随上述参考及适配保留，本项目自身代码的许可证仍见根目录 `LICENSE`。车万女仆的模型、贴图等美术资源另受上游 CC BY-NC-SA 4.0 及具体资源声明约束，代码的 MIT 许可不改变这些资源的许可条件。

### 许可证原文与分发位置

未经改写的上游 MIT 许可证全文保存在 [`src/main/resources/META-INF/licenses/TouhouLittleMaid-MIT.txt`](src/main/resources/META-INF/licenses/TouhouLittleMaid-MIT.txt)。构建产物同时包含 `META-INF/licenses/TouhouLittleMaid-MIT.txt` 与本文件 `META-INF/THIRD-PARTY-NOTICES.md`，以便随 JAR 保留原始版权声明、授权条款与免责声明。

---

## Clean Connected Glass

- 作者：aka_Jammy（发布包内署名 1_jammy）
- 项目与版本：[Clean Connected Glass 0.0.2](https://modrinth.com/resourcepack/clean-connected-glass/version/xvJ7iBOr)
- 上游许可：[CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/)
- 参考范围：普通透明无缝玻璃和玻璃板去掉中央斜纹、保留外轮廓的视觉设计。本项目使用自己的模型引用游戏自带贴图，未复制或打包上游纹理、CTM 规则或资源包，也不依赖 OptiFine 或 Continuity。

---

## Lamps

- 项目名称：Lamps（Lightest Lamps Mod）
- 作者/维护者：DcZipPL
- 源码仓库：<https://github.com/DcZipPL/lightestlampsmod>
- 上游原仓库许可证：MIT License
- 参考范围：为建筑玩家提供可藏在墙体、地板或天花板中的照明，保持建筑表面整洁。

Lamps 仅为功能设计提供灵感。本项目的透光照明在 NeoForge 上独立实现，未移植、复制或分发 Lamps 的代码及资源，也不依赖 Lamps。

---

## Bridging Mod

- 项目名称：Bridging Mod
- 作者/维护者：Will Scully（CG360；当前官方仓库由 squeeglii 维护）及 Bridging Mod 贡献者
- 项目主页：<https://modrinth.com/mod/bridging-mod>
- 源码仓库：<https://github.com/squeeglii/BridgingMod>
- 使用分支：`ver/1.21.1`（Mod 版本 2.7.0）
- 许可证：MIT License，`Copyright (c) 2023 Will Scully`

### 本项目中的使用范围

本项目的基岩式空中走搭功能移植并改编自 Bridging Mod 2.7.0（`ver/1.21.1` 分支）的客户端放置辅助实现，主要包括：

- 沿玩家视线方向按体素路径逐格查找可放置位置；
- 依据视线方向筛选可依附的方块面，并校验支撑方块是否为可依附的固体；
- 通过原版方块使用流程（`MultiPlayerGameMode#useItemOn`）完成放置。

移植过程中没有引入 Bridging Mod 的渲染提示、准星指示、Mixin 注入、配置界面以及 Dank Storage、Bank Storage、Sable 等兼容模块；这些部分在本项目中未使用。相关代码已按 MIT 要求保留原始版权声明，并经过适配与修改。

相关实现见：

- `src/main/java/com/emberstar/endbounember/client/BridgeAndWallJumpClient.java`
- `src/main/java/com/emberstar/endbounember/Config.java`

本项目代码以 GPLv3 发布，MIT 许可证与 GPLv3 兼容。

### MIT 许可证全文

```text
MIT License

Copyright (c) 2023 Will Scully

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

---

## Halo Mod

- 项目名称：Halo Mod（CurseForge 名称：Halo Customed）
- 作者：Azusa_Ke（AzusaKe）
- 仓库地址：<https://github.com/AzusaKe/Halo>
- 许可证：MIT License

### 本项目中的使用范围

星尘光环的渲染方式与物理表现参考自该项目，包括：

- 单个光环拆分为多张 PNG 图层、各图层独立配置尺寸、自转速度、公转轨道与浮动相位的分层绘制思路；
- 光环跟随实体头部、以头部坐标系为锚点定位的做法；
- 光环相对头部的偏移、倾斜与跟随表现。

上述内容在本项目中重新实现，未直接复制该项目的源代码文件。相关实现见：

- `src/main/java/com/emberstar/endbounember/client/HaloLayers.java`
- `src/main/java/com/emberstar/endbounember/EndboundEmberClient.java`

### 原始许可证全文

```text
MIT License

Copyright (c) 2025 Azusa_Ke

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

---

## Dis-Enchanting-Table

- 项目名称：Dis-Enchanting-Table
- 作者/组织：Cursee Development
- 参考分支：Minecraft 1.21.1
- 仓库地址：<https://github.com/Cursee-Development/Dis-Enchanting-Table/tree/1.21.1>
- 许可证：Unlicense（<https://github.com/Cursee-Development/Dis-Enchanting-Table/blob/1.21.1/LICENSE>）

### 本项目中的使用范围

本项目祛魔台最初参考该项目的 1.21.1 实现，仍保留其矮台顶面纹理、侧面纹理、原有 GUI 背景文件及相关来源署名。当前菜单与 GUI 已改为下述 EnchantmentCustomTable 的布局及默认交互，世界内模型和书本动画保持不变。旧版三槽库存与历史结果仍支持恢复迁移。上游代码与资源采用 Unlicense，与本项目其他代码及自制美术的许可证分别适用。

---

## EnchantmentCustomTable

- 项目名称：EnchantmentCustomTable
- 作者：River Quinn（GitHub：HatanoKawa）
- 仓库地址：<https://github.com/HatanoKawa/EnchantmentCustomTable>
- 参考分支：maint/1.21.x；提交：`0d369396693dcd930cb6860487d70dcf00a34ede`
- 上游元数据声明：MIT License

### 使用范围与适配

祛魔台 GUI 背景、左箭头、空书槽图标直接取自该项目；24 格分页布局、附魔转移、合并、拆分与全部导出规则适配自其自定义附魔台。适配目标为 Minecraft 1.21.1 / NeoForge 21.1.262；按钮操作改用原版容器按钮协议，保留本项目方块 ID、模型、贴图与书本渲染。此部分不因纳入本项目而改列为自制美术。

### 上游许可原文与范围说明

上游 `gradle.properties` 声明作者为 River Quinn、许可为 MIT License，但当前 `LICENSE.txt` 的版权及限定语仍针对 NeoForged MDK 模板。以下逐字保留该文件，不臆造作者的版权年份或扩张模板许可的适用范围。发布前仍应向上游确认其 MIT 声明对原创 GUI 图片与代码的覆盖范围。

```text
MIT License

Copyright (c) 2023 NeoForged project

This license applies to the template files as supplied by github.com/NeoForged/MDK


Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

---

## Avaritia Reborn（无尽贪婪重生）

- 项目名称：Avaritia Reborn
- 作者/版权持有人：IAFEnvoy 与 RainimatorModDev
- 项目主页：<https://www.curseforge.com/minecraft/mc-mods/avaritiareborn>
- 源码仓库：<https://github.com/IAFEnvoy/AvaritiaReborn>
- 参考版本：Minecraft 1.20.1 项目代码
- 许可证：MIT License，`Copyright (c) 2022 IAFEnvoy&RainimatorModDev`

### 本项目中的使用范围

本项目星尘黑洞实体的实现参考并使用了 Avaritia Reborn 中黑洞相关代码。相关实现位于：

- `src/main/java/com/emberstar/endbounember/entity/StardustBlackHoleEntity.java`

本项目的改动与适配不影响上游代码所适用的 MIT 许可证；上游版权声明及以下许可证文本随本声明保留。

### MIT 许可证全文

```text
MIT License
Copyright (c) 2022 IAFEnvoy&RainimatorModDev
Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

---

## 千位劫取（KiloSnatch）

- 项目名称：千位劫取（KiloSnatch）
- 作者：lianviolent
- 来源版本：1.0.0（Minecraft 1.21.1 / NeoForge）
- 上游许可：MIT License（上游 `neoforge.mods.toml` 声明）

### 本项目中的使用范围

大剑属性、程序劫掠效果及其命中叠层、范围引爆和冷却逻辑依据 KiloSnatch 1.0.0 反编译源码移植并适配到 `endbound_ember` 命名空间。对应实现位于 `item/KiloSnatchItem.java`、`item/KiloSnatchAbilities.java` 与 `effect/ModEffects.java`。原作者署名保留为 lianviolent

### MIT License

```text
MIT License

Copyright (c) dsh

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

---

## Yes Steve Model（YSM）

- 项目名称：Yes Steve Model
- 作者：tartaric_acid（酒石酸菌）及 YSM 制作组
- 项目主页：<https://modrinth.com/mod/yes-steve-model>
- 许可证：**All Rights Reserved（保留所有权利，非开源）**

### 版本与许可证说明

YSM 存在两份不同的代码来源，本项目只针对其中一份做兼容，二者不可混为一谈：

- **Modrinth 发布版（本项目实际兼容的目标，如 2.6.5）**：许可证为 All Rights Reserved，核心加密与渲染部分以 C++ 编写，模型文件为加密二进制。
- **GitHub 重构仓库**（<https://github.com/YesSteveModel/YesSteveModel>）：采用 Apache License 2.0，但该仓库为尚未完成的重构版本，README 明确说明「当前公开版本还未完成」「所有公开格式、Schema、内部协议和缓存布局均尚未冻结」，**并非本项目兼容的发布版**。该仓库的许可证不适用于 Modrinth 分发的发布版。

因此，本项目**不主张** YSM 发布版适用任何开源许可证条款，也不适用 Apache License 2.0。

### 本项目中的使用范围

祝福召唤的星荧女仆另提供可选增强路径：将本项目已获授权内嵌的星荧模型、贴图与完整动画脚本导出为 YSM 自定义模型包，读取客户端已加载模型列表，通过车万女仆原生 YSM 渲染支持播放物理动画。导出内容不含 YSM 程序或其内置资源；模型授权沿用下方星荧模型声明。未安装 YSM 时继续使用内置 Gecko 模型。

为确定兼容所需的运行时符号，本项目对 YSM **发布版 jar** 进行了字节码分析（反汇编），仅提取方法名、字段名、方法描述符与调用约定，用于判断 YSM 是否加载以及读取玩家头部骨骼姿态，使玩家佩戴光环时能在 YSM 模型头部正确锚定光环。星尘魔女实体已改为使用模组内嵌的星荧模型与自研渲染器，不依赖 YSM 渲染（星荧模型的内嵌声明见「星荧模型」一节）。具体而言：

- 分析产物仅限于混淆符号常量（见 `YsmSymbols.java`），未保留反编译所得的源代码；
- 未复制、未修改、未内嵌、未分发 YSM 的源代码、着色器、模型文件、动画文件、贴图或其他资源，本项目产物中不包含 YSM 的任何部分；
- 运行时通过 Java 反射与 Mixin 访问上述符号，不打包 YSM 的代码；
- 兼容层为可选软依赖：未安装 YSM 时相关 Mixin 不应用，光环自动回退到原版渲染路径。

相关实现见：

- `src/main/java/com/emberstar/endbounember/compat/ysm/`
- `src/main/resources/endbound_ember.ysm.mixins.json`

### 声明

本项目的 YSM 兼容功能为**非官方实现**，与 YSM 作者及制作组无任何隶属、合作或背书关系。YSM 的版权归其作者所有。若 YSM 作者对本兼容层的实现方式有异议，可通过项目仓库提出，我们会在后续版本中调整或移除相关功能。

---

## 星荧模型（星尘魔女内嵌模型资源）

- 来源：委托方提供的模型包 `星荧1.2.zip`（星荧 1.2，YSM 模型包格式）
- 原许可：[CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/)（署名-非商业性使用-相同方式共享 4.0 国际）
- 特别授权：模型原作者已特别授权本项目委托方修改、适配并在非商业范围内随本模组分发该模型

### 本项目中的使用范围

为让星尘魔女实体完全不依赖 YSM 等第三方模组，本项目将上述模型包中的模型数据内嵌到模组资源中，并由自研渲染器（`src/main/java/com/emberstar/endbounember/client/sorceress/`）解析与播放待机动画：

- `assets/endbound_ember/sorceress/models/main.json`：取自模型包 `models/main.json`（Bedrock 几何，未改动骨骼与方块数据）
- `assets/endbound_ember/sorceress/animations/main.animation.json`：取自模型包 `animations/main.animation.json`（运行时只用待机相关的眨眼、表情、服装、兽耳、头发与前发动画）
- `assets/endbound_ember/textures/entity/sorceress_model.png`：由模型包 `textures/default.png`（4000×4000）裁剪为左上 1024×1024 的 2 的幂尺寸贴图，保留全部像素内容，未重绘

模型、动画与贴图版权归原作者所有；内嵌资源仍适用 CC BY-NC-SA 4.0 与上述特别授权，仅随本模组用于非商业用途，不随本项目代码的 GPLv3 重新许可。

---

## ClassicBar（Classic Bar）

- 项目名称：Classic Bars（ClassicBar）
- 作者：tfarecnim（CurseForge 发布页；原始 JAR 的 `authors` 字段为 `Tfarecnim`）
- 项目发布页：<https://www.curseforge.com/minecraft/mc-mods/classic-bars>
- 原始仓库：<https://github.com/Tfarcenim/ClassicBar>
- 参考发布版：`classicbar-1.20.1-6.jar`（Minecraft 1.20.1 / Forge）
- 许可证：**MIT License**，依据上述 CurseForge 发布页及其许可证页面：<https://www.curseforge.com/minecraft/mc-mods/classic-bars/license>。
- 声明差异：参考 JAR 内 `META-INF/mods.toml` 写有 `license="Unlicense"`，与发布页的 MIT 声明不一致；JAR 未包含独立 LICENSE 文件。本项目保留这一差异说明，并随移植内容附上发布页的 MIT 许可全文及作者署名。
- 版权行说明：发布页的许可正文保留了 `Copyright (c) <year> <copyright holders>` 占位符。下方按原文保留，不补造年份或替换版权持有人；作者署名单独列于上方。

### 本项目中的使用范围

经典状态条参考本地 JAR 的 CFR 反编译结果（`BarInfo`、`StackingBarOverlay`、`Health`、`Food` 等）的展示行为，使用 Minecraft 1.21.1 / NeoForge 21.1.268 API 独立重新实现。包括按最大生命缩放的生命条、护甲、饥饿、空气、坐骑生命、伤害吸收及数值显示；护甲与吸收值超过 20 时采用分层配色。相关实现位于 `client/ClassicBarHud.java`，客户端配置位于 `Config.java`。

未直接复制 Forge 源码文件，未引入 ClassicBar 的 Forge 覆盖层 API、网络同步、第三方模组兼容或完整配置系统。没有复制或分发其图片、图标等资源：状态图标在运行时引用 Minecraft 原版 HUD 精灵，条形背景与填充由本项目自行绘制。原版资源仍受其原始条款约束。

### MIT 许可证全文

来源：<https://www.curseforge.com/minecraft/mc-mods/classic-bars/license>（保留原文及版权占位符，仅调整换行）。

```text
The MIT License

Copyright (c) <year> <copyright holders>

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in
all copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
THE SOFTWARE.
```

---

## Time Stop Clock

- 项目名称：Time Stop Clock
- 作者及原始版权：Suel_ki，`Copyright (c) 2025 Suel_ki`
- 项目主页：<https://www.curseforge.com/minecraft/mc-mods/time-stop-clock-mod>
- 官方仓库及许可证：<https://github.com/Suel-ki/TimeStopClock>
- 参考发布版：`timeclock-4.7.0-neoforge-1.21.1.jar`（4.7.0+neoforge）
- 许可证：MIT License

### 本项目中的使用范围

时光光环的局部时停参考了上述官方发布 JAR 的反编译实现，主要借鉴统一冻结判定、乘客链豁免、服务端同步时停状态，以及逐实体固定渲染插值的处理方式。相关实现经过修改，适配本项目按区块划定的局部范围，并补充了保留剩余延迟的方块/流体计划刻暂停。官方仓库当前仅提供说明和许可证，不将反编译结果标为上游公开源文件。

相关实现包括 `TimeStopAreas.java`、`TimeFreezeClient.java`、`TimeHaloSkills.java`、`TimeStopStatePayload.java`、`ServerLevelTimeStopMixin.java`、`ClientLevelTimeStopMixin.java`、`LevelRendererTimeStopMixin.java`、`ParticleEngineTimeStopMixin.java` 及 `LevelTicksTimeStopMixin.java`。本项目未打包上游完整模组、物品、资源或其 Architectury 依赖。原始版权与许可全文随本声明一同打包至 JAR 的 `META-INF/THIRD-PARTY-NOTICES.md`。

### MIT 许可证全文

```text
MIT License

Copyright (c) 2025 Suel_ki

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

---

## 简化 F3 HUD 参考项目

本项目的简化 F3 HUD（按 F3 用纯文字读数替换原版调试文字）在**设计与指标取舍**上参考了以下开源项目。相关实现见 `src/main/java/com/emberstar/endbounember/client/FPSHud.java` 与 `Config.java` 中的 `fpsHudEnabled` / `fpsHudX` / `fpsHudY`。

| 项目名称 | 作者 | 仓库 / 主页 | 许可证 | 参考的内容 |
| --- | --- | --- | --- | --- |
| BetterF3 | cominixo、TreyRuffy | <https://github.com/TreyRuffy/BetterF3> | MIT | 用自定义读数整体替换原版 F3 调试文字的思路；按行分组与对齐的排版方式 |
| FPS Overlay | HichamDev | <https://modrinth.com/mod/fps-overlay> | MIT | 无底色的纯文字浮层；帧率与 1% 低帧等指标的组合取舍；可拖动定位 |
| Show My FPS | IndruDev | <https://modrinth.com/mod/show-my-fps> | MIT | 极简单行读数的信息密度取舍；拖动调整位置的交互方式 |
| SimpleFPS | Partacus-SPQR | <https://modrinth.com/mod/simplefps> | MIT | 帧率与坐标组合的轻量 HUD 布局 |
| FPS Monitor | Ewy | <https://modrinth.com/mod/fps-monitor> | MIT | 帧率与内存等占用率并排显示的布局思路 |

### 本项目中的使用范围

- 上述项目**仅作设计参考**：本项目没有复制、改写或分发它们的源代码文件、着色器、贴图或其他美术资源，产物中不包含上述项目的任何部分。
- HUD 的绘制、帧率采样（200 tick 滑动窗口、1% 低帧统计）、三色阈值判断、CPU/GPU/内存占用率读取，以及位置拖动编辑界面，均为本项目基于 Minecraft 1.21.1 / NeoForge 21.1.268 官方 API 独立编写。
- 原版 F3 的开启状态通过 `Minecraft#getDebugOverlay().showDebugScreen()` 读取，不使用任何第三方模组的注入或兼容代码。

### 版权声明

以下版权行分别属于上述项目，均为 MIT License 发布，下方许可证全文适用于各版权行：

- BetterF3：`Copyright (c) cominixo, TreyRuffy`
- FPS Overlay：`Copyright (c) HichamDev`
- Show My FPS：`Copyright (c) IndruDev`
- SimpleFPS：`Copyright (c) Partacus-SPQR`
- FPS Monitor：`Copyright (c) Ewy`

```text
MIT License

Copyright (c) 各项目作者，见上方「版权声明」列表

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```
