# VillageShop

村人やプレイヤーの見た目のNPCを右クリックすると開く、カスタムショップを作れる Minecraft MOD です。

- 対応: Minecraft **1.20.1** / Forge **47.x**
- MOD ID: `village_shop`
- バージョン: 1.4.0

---

## できること

- エンティティの NBT に **`shopName`** タグ（`ForgeData:{shopName:"..."}`）を付けると、右クリックでそのショップが開きます（村人・ショップNPC・その他のMOB）
- プレイヤーと同じ見た目の動かない **ショップNPC** を追加しました。プレイヤーの頭を持って右クリックすると、その頭のスキンになります。防具を着せることもできます
- 1ショップにつき **最大10ページ（1ページ36スロット、合計360スロット）** まで商品を並べられます
- 1商品につき **コスト（支払い）を最大4つ** 設定できます
- コストの種類は3つです

| 種類 | 内容 |
|---|---|
| アイテム | 指定したアイテムを指定個数消費します（NBTも区別します） |
| スコア(個人) | スコアボードの objective から、**購入者のプレイヤー名** のスコアを消費します |
| スコア(チーム) | スコアボードの objective から、**購入者が所属するチーム名** のスコアを消費します |

- 支払い条件は2つから選べます
  - **すべて必要**: 設定したコストを全部支払います（同じアイテム・同じスコアのコストが複数あれば合計して判定します）
  - **いずれか1つ**: 上から順に見て、最初に払えるコスト1つだけを支払います
- コマンドに加えて、**設定UI（GUI）** からも商品を設定できます（OP限定）

---

## 導入

1. Forge 1.20.1 をインストールします
2. `village_shop-1.4.0.jar` を `mods` フォルダに入れます
3. マルチプレイでは **サーバーとクライアントの両方** に入れてください（通信プロトコルが 2.2 になったため、古い版とは接続できません）

---

## 使い方（プレイヤー）

1. ショップ村人（またはショップNPC）を右クリックするとショップ画面が開きます
2. 商品を **左クリック** して選択します（黄色の枠）
3. 画面右のパネルの購入ボタンを押します

| ボタン | 内容 |
|---|---|
| 1個購入 | 取引を1回行います |
| 10個購入 | 取引を10回行います |
| 64個購入 | 取引を64回行います |
| 買えるだけ購入 | 支払える限り取引を繰り返します（インベントリがいっぱいになると止まります） |

   - 「1個」は取引1回分です。販売数が2個以上の商品なら、1回でその個数を受け取ります
   - 途中で支払いが足りなくなったら、そこで止まります
   - **10個購入・64個購入** は、その回数ぶん支払えないときは押せません（グレー表示）
   - **Shift + 左クリック** で、選択と同時に1個購入できます
4. ページは右パネル上の **◀ ▶** か、**マウスホイール** で切り替えます
5. 商品にマウスを乗せると、次の内容が表示されます
   - 支払い条件（すべて必要 / いずれか1つ）
   - 各コストを払えるか（✔ / ✘）と、所持数・所持スコア
   - 購入可能 / 金額不足
6. 払えない商品は赤く表示されます
7. 商品アイコンの四隅には、コストが小さく表示されます
   - アイテムのコスト → そのアイテム
   - スコア(個人) → 紙
   - スコア(チーム) → 白い旗

> チームスコアの商品は、チームに所属していないと購入できません。

---

## ショップの作り方（OP）

### 1. 村人・ショップNPCを用意する

クリエイティブタブ「村人ショップ」に、次の道具があります。

| アイテム | 効果 |
|---|---|
| 村人生成 | 村人を召喚します（AIなし・無音）。金床で名前を付けたアイテムなら、その名前を村人の名前と `shopName` タグに設定します |
| ショップNPC生成 | プレイヤーの見た目のショップNPCを召喚します（召喚した人の方を向きます）。名前を付けたアイテムなら、その名前を NPC の名前と `shopName` タグに設定します |
| 回転 | 右クリックするたびに45°回転させます（村人・NPC） |
| 職業変更 | 右クリックするたびに村人の職業を切り替えます（村人のみ） |
| shopName変更 | 金床で付けたアイテムの名前を、右クリックしたエンティティの `shopName` タグに設定します。**スニーク＋右クリック** で紐づけを解除します（OPのみ・村人やNPC以外のエンティティにも使えます）。エンティティの表示名は変わりません |
| 無敵切替 | 無敵（Invulnerable）を切り替えます（村人・NPC） |

### 2. ショップを紐づける（shopName タグ）

どのショップを開くかは、エンティティの **名前ではなく NBT の `shopName`** で決まります（Forge の永続データ `ForgeData` に保存されます）。紐づけ方は次のどれかです。

- 金床でショップ名を付けた **shopName変更** アイテムで右クリックする（スニーク＋右クリックで解除）
- 名前を付けた「村人生成」「ショップNPC生成」で召喚する
- 紐づいていない村人・NPCを OP が **スニーク＋素手で右クリック** → ショップ一覧から選ぶ（新しい名前を入力して作成も可）
- コマンド: `/villageShop bind <対象> <ショップ名>`（解除は `/villageShop unbind <対象>`）
- バニラのコマンドで直接指定:

```mcfunction
/summon minecraft:villager ~ ~ ~ {NoAI:1b,ForgeData:{shopName:"武器屋"}}
/summon village_shop:shop_npc ~ ~ ~ {ForgeData:{shopName:"武器屋"}}
/data merge entity @e[type=villager,limit=1,sort=nearest] {ForgeData:{shopName:"武器屋"}}
/data get entity @e[limit=1,sort=nearest] ForgeData.shopName
```

> 旧バージョンで「名前」で開いていた村人は、最初に右クリックしたときに自動で `shopName` タグが付きます（名前と同じショップが存在する場合のみ）。

### 3. ショップNPCのスキンを変える

OP（またはクリエイティブ）が **プレイヤーの頭（player_head）** を持ってショップNPCを右クリックすると、その頭のスキンになります。

```mcfunction
/give @p minecraft:player_head{SkullOwner:"Notch"}
```

- 細腕（Alex型）のスキンにも対応しています
- 持ち主のない普通のプレイヤーの頭で右クリックすると、デフォルトのスキンに戻ります
- 頭アイテムは消費されません
- NPC は AIなし・押されない・デスポーンしません。サバイバルの攻撃ではダメージを受けません（クリエイティブで殴るか `/kill` で消せます）

### 4. ショップNPCに防具を着せる

**クリエイティブモードの OP**（権限レベル2以上）だけが着脱できます。

| 操作 | 効果 |
|---|---|
| 防具を持って右クリック | その部位に装備させます（同じ部位の防具は置き換え） |
| ハサミを持って右クリック | 防具をすべて外します |

- ヘルメット・チェストプレート・レギンス・ブーツのほか、くり抜いたカボチャ・MOBの頭・エリトラも着せられます（プレイヤーの頭はスキン変更になります）
- 防具はワールドに保存されます。倒されたときは着せた防具をドロップします
- 条件を満たさないプレイヤーが防具やハサミで右クリックしたときは、通常どおりショップが開きます

```mcfunction
# コマンドで着せる場合
/data merge entity @e[type=village_shop:shop_npc,limit=1,sort=nearest] {ArmorItems:[{id:"minecraft:diamond_boots",Count:1b},{},{},{id:"minecraft:diamond_helmet",Count:1b}]}
```

### 5. 設定UIを開く

次のどれかで開けます（権限レベル2以上が必要です）。

- ショップが紐づいた村人・NPCを **スニーク＋素手で右クリック**
- ショップ画面右上の **「編集」** ボタン（OPのときだけ表示されます。OPかどうかはサーバーが判定します）
- `/villageShop edit` … ショップ一覧画面（既存ショップの選択・新規作成）
- `/villageShop edit <ショップ名>` … そのショップの編集画面

### 6. 設定UIの操作

```
┌──────────────────────────────────────────────┐
│ ショップ編集: 名前                              │
│ [ショップの36スロット]   スロット N             │
│                          販売 [□] × [個数]      │
│                          [支払い: すべて必要]    │
│ インベントリ             コスト1 [種類] ...      │
│ [自分のインベントリ]     コスト2 [種類] ...      │
│                          コスト3 [種類] ...      │
│                          コスト4 [種類] ...      │
│                          [保存][削除][一覧][閉じる]│
└──────────────────────────────────────────────┘
```

1. 左上のスロットをクリックして、編集するスロットを選びます（黄色の枠）
   - 右パネル上の **◀ ▶** でページを切り替えます。**+ページ** で新しい空のページに移動します（最大10ページ）
2. 右の **販売欄** をクリックして選択し（緑の枠）、左下の **インベントリのアイテム** をクリックすると設定されます
   - 個数はアイテムのスタック数が入ります。あとから数値を変えられます
   - 販売アイテムを設定すると、自動でコスト1の欄が選択されます
3. コストの **[種類] ボタン** を押すと、`なし → アイテム → スコア(個人) → スコア(チーム)` の順に切り替わります
   - **アイテム**: 欄を選んでインベントリのアイテムをクリックし、個数を入力します
   - **スコア**: objective 名を入力するか、**▼** ボタンで既存の objective を順に切り替えます。右の欄に消費量を入力します
4. **[支払い]** ボタンで「すべて必要」と「いずれか1つ」を切り替えます
5. **保存** を押すと反映されます。開いている他のプレイヤーのショップ画面にもすぐ反映されます
6. **削除** を押すと、選択中のスロットが空になります

補足:
- 欄を **右クリック** すると、その欄のアイテムがクリアされます
- 存在しない objective は保存できません（先に `/scoreboard objectives add` で作ってください）
- 販売数の上限は 6400 個です（スタック上限ごとに分けて渡されます）

---

## コマンド

すべて権限レベル2以上が必要です。

### UI

| コマンド | 説明 |
|---|---|
| `/villageShop edit` | ショップ一覧画面を開く |
| `/villageShop edit <shop>` | 編集画面を開く（無ければ作成） |

### 紐づけ

| コマンド | 説明 |
|---|---|
| `/villageShop bind <targets> <shop>` | 対象エンティティに `shopName` タグを付ける |
| `/villageShop unbind <targets>` | 対象エンティティの `shopName` タグを外す |

### ショップ管理

| コマンド | 説明 |
|---|---|
| `/villageShop shop create <shop>` | ショップを作成 |
| `/villageShop shop delete <shop>` | ショップを削除（データファイルも削除） |
| `/villageShop shop list` | ショップ一覧と商品数を表示 |

### 商品の設定

`<slot>` は 0〜359 です。`ページ番号(0から) × 36 + ページ内の位置` で指定します（1ページ目 = 0〜35、2ページ目 = 36〜71、3ページ目 = 72〜107 …）。

| コマンド | 説明 |
|---|---|
| `/villageShop setting <shop> set <slot> <item> <count>` | 販売アイテムを設定（設定済みのコストはそのまま） |
| `/villageShop setting <shop> cost <slot> <1-4> item <item> <count>` | コストをアイテムにする |
| `/villageShop setting <shop> cost <slot> <1-4> score <objective> <amount> player` | コストを個人スコアにする |
| `/villageShop setting <shop> cost <slot> <1-4> score <objective> <amount> team` | コストをチームスコアにする |
| `/villageShop setting <shop> cost <slot> <1-4> remove` | コストを削除 |
| `/villageShop setting <shop> mode <slot> all` | 支払い条件を「すべて必要」にする |
| `/villageShop setting <shop> mode <slot> any` | 支払い条件を「いずれか1つ」にする |
| `/villageShop setting <shop> info <slot>` | スロットの内容を表示 |
| `/villageShop setting <shop> remove <slot>` | スロットを空にする |
| `/villageShop setting <shop> clear` | ショップの全スロットを空にする |
| `/villageShop setting <shop> set <slot> <item> <count> score <objective> <amount> player` | 個人スコアをコストにして設定 |
| `/villageShop setting <shop> set <slot> <item> <count> score <objective> <amount> team` | チームスコアをコストにして設定 |
| `/villageShop setting <shop> add <item> <count> score <objective> <amount> player\|team` | スコアをコストにして空いているスロットに追加 |

コストの番号について: 空いている番号を指定すると、末尾に追加されます。削除すると後ろのコストが前に詰められます。
`add` / `set` の `score` で指定できるコストは1つです。2つ目以降は `cost <slot> <2-4> ...` で追加してください。

#### 旧形式（互換用）

| コマンド | 説明 |
|---|---|
| `/villageShop setting <shop> add <item> <count> <buy1> <buy1count>` | 空いているスロットに追加 |
| `/villageShop setting <shop> add <item> <count> <buy1> <buy1count> <buy2> <buy2count> <requiresBoth> <slot>` | 通貨2つで指定スロットに追加 |
| `/villageShop setting <shop> set <slot> <item> <count> <buy1> <buy1count>` | 通貨1つで設定 |
| `/villageShop setting <shop> set <slot> <item> <count> <buy1> <buy1count> <buy2> <buy2count> <requiresBoth>` | 通貨2つで設定 |

`requiresBoth` が `true` なら「すべて必要」、`false` なら「いずれか1つ」になります。

### 設定例

```mcfunction
# 個人の coin を30消費してダイヤの剣を空きスロットに追加
/villageShop setting 武器屋 add minecraft:diamond_sword 1 score coin 30 player

# スロット5：チームの teamPoint を50消費して金リンゴ3個
/villageShop setting 武器屋 set 5 minecraft:golden_apple 3 score teamPoint 50 team

# 2つ目のコストとしてエメラルド10個も必要にする
/villageShop setting 武器屋 cost 5 2 item minecraft:emerald 10
```
# スコアボードとチームを準備
/scoreboard objectives add coin dummy
/scoreboard objectives add teamPoint dummy
/team add red
/team join red @p
/scoreboard players set @p coin 100
/scoreboard players set red teamPoint 500

# ショップ「武器屋」のスロット0: ダイヤの剣1本
/villageShop shop create 武器屋
/villageShop setting 武器屋 set 0 minecraft:diamond_sword 1

# エメラルド10個 + 個人コイン30 + チームポイント50 をすべて支払う
/villageShop setting 武器屋 cost 0 1 item minecraft:emerald 10
/villageShop setting 武器屋 cost 0 2 score coin 30 player
/villageShop setting 武器屋 cost 0 3 score teamPoint 50 team
/villageShop setting 武器屋 mode 0 all
```

`/villageShop bind @e[type=villager,limit=1,sort=nearest] 武器屋` で近くの村人に紐づけると、右クリックでこのショップが開きます。

---

## データの保存場所

### ショップ

```
<ワールド>/data/VillageShop/<ショップ名>.dat
```

- ショップ1つにつき1ファイル（圧縮NBT）です
- 旧バージョン（`currency1` / `currency2` / `requiresBoth` 形式）のデータもそのまま読み込めます。次に保存したときに新しい形式で書き直されます

### エンティティ側

```
{ForgeData:{shopName:"武器屋"}}          … 全エンティティ共通
{Skin:{Name:"Notch", Id:[I;...], Properties:{textures:[...]}}}   … ショップNPCのスキン
{ArmorItems:[足, 脚, 胴, 頭]}                 … ショップNPCの防具（バニラのMOBと同じ形式）
```

### 1スロット分のNBT（新形式）

```
{
  slot: 0,
  item: {id:"minecraft:diamond_sword", Count:1b},
  sellCount: 1,
  requiresAll: 1b,
  costs: [
    {type:"item",         amount:10, item:{id:"minecraft:emerald", Count:1b}},
    {type:"score_player", amount:30, objective:"coin"},
    {type:"score_team",   amount:50, objective:"teamPoint"}
  ]
}
```

---

## ビルド

必要なもの: JDK 17

```powershell
.\gradlew build
```

`build\libs\village_shop-<version>.jar` が生成されます。

開発中の起動:

```powershell
.\gradlew runClient
```

---

## ソース構成

```
com.ryouhei.VillageShop
├─ Main.java                      MOD本体・登録
├─ Data/ShopData
│   ├─ ShopData.java              1スロット分のデータ・支払い判定
│   ├─ ShopCost.java              コスト1つ（アイテム / 個人スコア / チームスコア）
│   ├─ ScoreProvider.java         スコア取得（サーバー: 実スコア / クライアント: スナップショット）
│   ├─ ShopTransaction.java       購入処理（サーバー）
│   ├─ ShopEditorService.java     設定UIのサーバー処理・権限チェック
│   ├─ ShopBinding.java           エンティティの shopName タグの読み書き
│   ├─ ServerShopData.java        ショップ1つ分の保存・同期
│   ├─ ShopDataManager.java       全ショップの管理
│   └─ ClientShopData.java        クライアント側のショップデータ
├─ Event
│   ├─ Commands/ShopSetting.java  /villageShop コマンド
│   ├─ Server/ServerEvents.java   村人の右クリック・サーバー起動/停止
│   ├─ Client/ClientEvent.java
│   └─ Client/ClientModEvents.java  NPCレンダラーの登録
├─ Entity
│   ├─ ShopNpcEntity.java         プレイヤーの見た目の動かないショップNPC
│   ├─ ModEntities.java           エンティティ登録
│   └─ Client/ShopNpcRenderer.java  NPCの描画（頭のスキン・細腕・防具対応）
├─ Item                           村人/NPC用の道具アイテム（SummonShopNpcItem など）
├─ net
│   ├─ NetworkHandler.java        パケット登録
│   └─ ShopPackets
│       ├─ BuyItemPacket            C→S 購入（回数指定 / 買えるだけ）
│       ├─ RequestShopEditorPacket  C→S 編集画面/一覧を開く要求
│       ├─ SaveShopSlotPacket       C→S スロット保存/削除
│       ├─ OpenShopGuiPacket        S→C ショップ画面を開く
│       ├─ ShopDataSyncPacket       S→C ショップデータ・スコアの同期
│       ├─ OpenShopListPacket       S→C ショップ一覧画面を開く
│       └─ OpenShopEditorPacket     S→C 編集画面を開く/更新
└─ Screen
    ├─ ClientPacketHandler.java   パケット受信後の画面処理（クライアント専用）
    ├─ ScreenManager.java
    ├─ Shop/                      ショップ画面
    ├─ Slots/                     ショップ用スロット
    └─ Editor/                    設定UI（ShopEditorScreen / ShopListScreen）
```

### 補足（仕組み）

- スコアボードの値は、表示中の objective 以外はクライアントに送られません。そのため、ショップを開いたときと購入した後に、サーバーがそのショップで使うスコアの現在値をクライアントに送っています。ショップ画面のツールチップの ✔ / ✘ はこの値で判定しています
- 実際の購入判定と消費は、すべてサーバー側でもう一度行います
- 設定UIからの保存要求は、サーバー側で権限レベル2以上かを確認しています

---

## 変更履歴

### 1.4.0
- ショップNPCに防具を着せられるようにしました（クリエイティブの OP が防具を持って右クリック、ハサミで右クリックすると全部外す）
- ショップNPCの描画で、防具・頭にかぶったブロック・エリトラを表示するようにしました
- 通信プロトコルの変更はありません（1.3.0 と同じ 2.2）

### 1.3.0
- ショップの紐づけを、エンティティの名前から **NBT タグ `ForgeData.shopName`** に変更しました（旧データは右クリック時に自動で移行します）
- `/villageShop bind` / `unbind` コマンドを追加しました
- 紐づいていない村人・NPCを OP がスニーク＋素手で右クリックすると、ショップを選んで紐づけられるようにしました
- **ショップNPC**（プレイヤーの見た目・動かないMOB）と「ショップNPC生成」アイテムを追加しました。プレイヤーの頭で右クリックするとスキンが変わります
- 10個購入・64個購入は、その回数ぶん支払えないときは押せないようにしました
- 「編集」ボタンは、サーバーが OP と判定したプレイヤーにだけ表示するようにしました
- 通信プロトコルを 2.2 に変更しました
- - 「名前変更」アイテムを「shopName変更」アイテムに変更しました（`shopName` タグを設定・スニークで解除）
- `add` / `set` コマンドで、スコア（個人 / チーム）をコストに指定できるようにしました

### 1.2.0
- ページを追加しました（最大10ページ、360スロット）。ショップ画面・設定UIの両方でページを切り替えられます
- ショップ画面の右に購入パネルを追加しました（1個購入 / 10個購入 / 64個購入 / 買えるだけ購入）
- 商品のクリックは「選択」になりました（Shift+クリックで即1個購入）
- コマンドの `<slot>` を 0〜359 に拡張しました
- 通信プロトコルを 2.1 に変更しました

### 1.1.1
- コストを最大4つに拡張しました
- スコアボードのコストを追加しました（個人 / チーム）
- 設定UIを追加しました（ショップ一覧・編集画面、ショップ画面の「編集」ボタン、スニーク右クリック）
- コマンドを追加しました: `set`（販売アイテムのみ）、`cost`、`mode`、`info`、`edit`
- ショップ画面のツールチップに、コストごとの支払い可否と所持数を表示するようにしました
- 販売数を 128 個以上にできるようにしました（上限 6400）
- 修正: `remove` が保存されていなかった
- 修正: `add` がスロット35を使えなかった
- 修正: `set` のスロット上限が36になっていた
