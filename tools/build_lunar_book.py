"""Generate the localized lunar guide and original schematic illustrations."""
import json
import random
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'src/main/resources/assets/endbound_ember'
BOOK = ASSETS / 'patchouli_books/endbound_ember'
EVENTS = [
    ('blood', '血月', 'Blood Moon', '#e84646', False,
     '怪物自然生成容量为平时的 2.25 倍，默认无法睡眠跳夜。和平难度仍保持和平。容量提高不代表立即刷出固定数量的怪物。',
     'Natural monster spawn capacity is 2.25x normal. Sleep cannot skip the night by default. Peaceful difficulty stays peaceful. This does not instantly spawn a fixed number of monsters.'),
    ('harvest', '丰收之月', 'Harvest Moon', '#ffd46a', False,
     '成熟作物的指定产物掉落为 2 倍。默认包括小麦、胡萝卜、马铃薯和甜菜根，并兼容符合标签与成熟作物条件的模组作物。未成熟作物不享受奖励，种子不主动加入奖励列表。',
     'Eligible produce from mature crop blocks drops at 2x normal. Wheat, carrots, potatoes and beetroot are included, plus compatible tagged modded crops. Immature crops get no bonus; seeds are not explicitly added to the reward list.'),
    ('blue', '蓝月', 'Blue Moon', '#55dddd', False,
     '获得幸运 I、2 倍正数经验；铁砧和附魔台实际消耗等级为 0.5 倍，向上取整且非零费用至少为 1。信标水平作用半径为 1.5 倍。附魔等级门槛、强度和青金石消耗保持原规则。',
     'Luck I and 2x positive XP gains. Anvil and enchanting level consumption is 0.5x, rounded up with a minimum paid cost of 1. Beacon horizontal range is 1.5x. Enchanting requirements, power and lapis costs are unchanged.'),
    ('super', '超级月亮', 'Super Moon', '#ffffff', True,
     '月亮可见直径约为平时的 2 倍。史莱姆可在更多主世界地表区域自然生成，仍需满足亮度、空间和生成上限等条件。',
     'The visible moon diameter is approximately 2x normal. Slimes can naturally spawn in more Overworld surface areas, while still respecting light, space and spawn-cap rules.'),
    ('super_blood', '超级血月', 'Super Blood Moon', '#ff3030', True,
     '鲜红色巨月，可见直径约 2 倍。怪物自然生成容量提高到 4.5 倍，默认禁止睡眠跳夜；和平难度不强行生成怪物。',
     'A giant vivid-red moon, approximately 2x the ordinary diameter. Natural monster spawn capacity is 4.5x; sleep cannot skip the night by default. Peaceful difficulty is respected.'),
    ('super_harvest', '超级丰收之月', 'Super Harvest Moon', '#ffdb63', True,
     '金色巨月，可见直径约 2 倍。符合条件的成熟作物产物掉落提高到 4 倍，继续遵守普通丰收之月的成熟度及物品标签限制。',
     'A giant golden moon, approximately 2x the ordinary diameter. Eligible mature-crop produce drops at 4x normal, following the same crop maturity and item-tag rules as Harvest Moons.'),
    ('super_blue', '超级蓝月', 'Super Blue Moon', '#33ffff', True,
     '青蓝色巨月，可见直径约 2 倍。幸运 V、4 倍正数经验；铁砧与附魔台实际等级消耗为 0.25 倍，向上取整且至少为 1；信标水平半径为 2 倍。附魔门槛、强度与青金石消耗保持原规则。',
     'A giant cyan-blue moon, approximately 2x the ordinary diameter. Luck V, 4x positive XP, 0.25x anvil/enchanting level consumption (rounded up, minimum paid cost 1), and 2x beacon horizontal range. Enchanting requirements, power and lapis costs are unchanged.'),
]


def write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')


for index, (event, cn, en, color, large, effect_cn, effect_en) in enumerate(EVENTS):
    image = Image.new('RGB', (256, 128), '#080b16')
    draw = ImageDraw.Draw(image)
    rng = random.Random(31)
    for _ in range(65):
        x, y = rng.randrange(256), rng.randrange(128)
        draw.point((x, y), fill='#62697d')
    radius = 40 if large else 20
    rgb = tuple(bytes.fromhex(color[1:]))
    for r in range(radius + 14, radius, -1):
        fade = (radius + 15 - r) / 150
        draw.ellipse((128-r, 64-r, 128+r, 64+r), fill=tuple(int(v*fade) for v in rgb))
    draw.ellipse((128-radius, 64-radius, 128+radius, 64+radius), fill=rgb)
    for _ in range(24):
        x, y = rng.uniform(-.8, .8), rng.uniform(-.8, .8)
        crater = rng.uniform(.04, .10)
        if x*x+y*y > (.9-crater)**2:
            continue
        x, y, r = 128+x*radius, 64+y*radius, crater*radius
        draw.ellipse((x-r, y-r, x+r, y+r), fill=tuple(int(v*.70) for v in rgb))
    image_path = ASSETS / f'textures/gui/book/lunar/{event}.png'
    image_path.parent.mkdir(parents=True, exist_ok=True)
    image.save(image_path)
    for lang in ('zh_cn', 'zh_tw', 'zh_hk', 'en_us'):
        english = lang == 'en_us'
        title = en if english else cn
        appearance = ('Illustration: color and relative size. Resource packs and shaders may change the actual appearance.' if english else
                      '外观示意：展示色调与相对大小。实际画面会随月相、资源包和光影变化。')
        trigger = ('Natural occurrence: full moon only; all super events share a minimum 20-day gap.' if large else
                   'Natural occurrence: any moon phase; special events share a minimum 4-day gap.') if english else (
                   '自然触发：仅限满月，所有超级事件共用至少 20 个世界日的间隔。' if large else
                   '自然触发：不限月相，特殊事件共用至少 4 个世界日的间隔。')
        if large:
            trigger += (' Also respects the shared 4-day special-event gap.' if english else '同时遵守特殊事件共用的 4 日间隔。')
        write(BOOK / lang / 'entries' / f'lunar_{event}.json', {
            'name': title, 'category': 'endbound_ember:lunar_events', 'icon': 'minecraft:clock', 'sortnum': index+1,
            'pages': [
                {'type': 'patchouli:image', 'images': [f'endbound_ember:textures/gui/book/lunar/{event}.png'], 'title': title, 'text': appearance},
                {'type': 'patchouli:text', 'title': 'Effects' if english else '事件效果', 'text': effect_en if english else effect_cn},
                {'type': 'patchouli:text', 'title': 'When it occurs' if english else '何时出现',
                 'text': trigger + ('$(br2)Default effects are listed here; server configuration may change probabilities and multipliers.' if english else '$(br2)本书列出默认效果；服务器配置可以调整概率、间隔和倍率。')}
            ]})

for lang in ('zh_cn', 'zh_tw', 'zh_hk', 'en_us'):
    english = lang == 'en_us'
    write(BOOK / lang / 'categories/lunar_events.json', {
        'name': 'Lunar Events' if english else '月亮事件',
        'description': 'Recognize seven special moons and learn their effects.' if english else '认识七种特殊月亮，了解它们的外观、效果与出现条件。',
        'icon': 'minecraft:clock', 'sortnum': 8})
    intro = ('Special moons occur in the Overworld, from sunset (12000 ticks) until the next day. Only one event is active per night. The selected event is saved with the world and synchronized to players joining later.$(br2)All events end at daybreak. Their effects do not carry into other dimensions.' if english else
             '特殊月亮只在主世界出现，从黄昏（12000 刻）持续到次日。一晚最多一种事件，结果随世界保存，中途进入的玩家也会收到同步与提示。$(br2)天亮后事件结束，进入其他维度后不享受月亮效果。')
    rules = ('Default eligible-night chances: Blood, Harvest and Blue each 10%; plain Super and each colored Super variant each 5%. Super events require a full moon and a shared 20-day cooldown; all events also share a 4-day gap.$(br2)Super variants replace the ordinary bonuses rather than stacking with them. Only the plain Super Moon expands slime spawning.' if english else
             '默认符合条件的夜晚：血月、丰收之月、蓝月各 10%；超级月亮、超级血月、超级丰收之月、超级蓝月各 5%。超级系列仅限满月，共用 20 日间隔；全部特殊事件还共用 4 日间隔。$(br2)超级系列的倍率替换普通倍率，不重复叠加。只有普通超级月亮额外放宽史莱姆生成区域。')
    visuals = ('Each entry contains an original schematic illustration. Super moons have roughly twice the visible diameter.$(br2)Complementary Reimagined has a targeted adapter for procedural moon color and size. Other shader packs may draw their own moon and require separate support.$(br2)Server settings take priority over the default values shown in this guide.' if english else
               '各条目配有独立绘制的外观示意图，超级系列的可见直径约为普通月亮的两倍。$(br2)Complementary Reimagined 已定向适配程序化月亮的颜色与尺寸。其他光影若自行绘制月亮，可能需要单独适配。$(br2)服务器配置优先于本书列出的默认数值。')
    credits = ('The Blood, Harvest, Blue and super-series event designs were inspired by Enhanced Celestials.$(br2)Thanks to Corgi Taco (CorgiTaco) and its contributors. These events are independently implemented in Endbound Ember.$(br2)Upstream code is LGPL-3.0. Its code, art and audio are not bundled here. This credit does not imply upstream endorsement.' if english else
               '血月、丰收之月、蓝月及超级系列的玩法设计参考自 Enhanced Celestials。$(br2)感谢原作者 Corgi Taco（CorgiTaco）及其贡献者。终界余烬在自身框架中独立实现了这些事件。$(br2)原项目代码使用 LGPL-3.0 许可；本功能未复制或打包其代码、美术与音频。此致谢不代表原作者参与或为本项目背书。')
    write(BOOK / lang / 'entries/lunar_credits.json', {
        'name': 'Design Credits' if english else '玩法来源与致谢',
        'category': 'endbound_ember:lunar_events', 'icon': 'minecraft:writable_book', 'sortnum': 99,
        'pages': [
            {'type': 'patchouli:text', 'title': 'Thank you' if english else '感谢原作者', 'text': credits},
            {'type': 'patchouli:link', 'url': 'https://github.com/CorgiTaco-MC/Enhanced-Celestials',
             'link_text': 'Enhanced Celestials',
             'text': 'Visit the original project to learn about its events and support its authors.' if english else
                     '点击下方按钮访问原项目，了解原版月亮事件，并支持原作者与贡献者。'}]})
    write(BOOK / lang / 'entries/lunar_overview.json', {
        'name': 'A Guide to Special Moons' if english else '特殊月夜指南', 'category': 'endbound_ember:lunar_events',
        'icon': 'minecraft:spyglass', 'sortnum': 0,
        'pages': [{'type': 'patchouli:text', 'title': title, 'text': text} for title, text in [
            ('Special nights' if english else '不一样的夜晚', intro),
            ('Occurrence' if english else '出现规律', rules),
            ('Appearance' if english else '识别外观', visuals)]]})

print('Generated 4 localized categories, 36 entries (including credits) and 7 original illustrations.')
