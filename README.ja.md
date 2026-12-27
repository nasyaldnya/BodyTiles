<div align="center">

<img src="docs/images/icon.png" width="104" alt="BodyTiles">

# BodyTiles

**Garminのデータを表示する、自分でデザインできるヘルスウィジェット。Androidのスマートフォンとタブレットに対応。**

<a href="README.md">English</a> · <a href="README.ar.md">العربية</a> · <a href="README.zh-CN.md">简体中文</a> · <b>日本語</b>

<a href="https://github.com/nasyaldnya/BodyTiles/releases/latest"><img src="https://img.shields.io/badge/APK%E3%82%92%E3%83%80%E3%82%A6%E3%83%B3%E3%83%AD%E3%83%BC%E3%83%89-B45309?style=for-the-badge&logo=android&logoColor=white" height="40" alt="APKをダウンロード"></a>

<img src="https://img.shields.io/badge/Android-12%2B-2E7D78?style=flat-square" alt="Android 12+">
<img src="https://img.shields.io/badge/%E8%A8%80%E8%AA%9E-4-6B5BA8?style=flat-square" alt="言語: 4">
<img src="https://img.shields.io/badge/%E3%83%87%E3%83%BC%E3%82%BF-%E7%AB%AF%E6%9C%AB%E3%81%AE%E4%B8%AD%E3%81%A0%E3%81%91-1B3558?style=flat-square" alt="データ: 端末の中だけ">
<a href="LICENSE"><img src="https://img.shields.io/badge/Apache-2.0-555?style=flat-square" alt="Apache-2.0"></a>

<picture>
<source media="(prefers-color-scheme: dark)" srcset="docs/images/ja/hero-dark.webp">
<img src="docs/images/ja/hero-light.webp" width="920" alt="タブレットとスマートフォンのホーム画面いっぱいに並ぶBodyTilesのウィジェット">
</picture>

</div>

BodyTilesは、あなた専用のAPIキーでGarmin Connectからデータを読み取り、ホーム画面と、自由に並べられるページに表示します。すべて端末の中だけで動きます。画像はすべてデモデータです。

## いつも見る場所に、自分のデータを

### ホーム画面

数字ひとつから詳しいレポートまで、3つのサイズ。組み合わせ、大きさを変え、1ページを埋められます。ライトとダークのテーマにも合わせて変わります。

<p align="center"><img src="docs/images/ja/phones.webp" width="860" alt="BodyTilesのウィジェットを並べた3つのホーム画面、ライトとダーク"></p>

<table>
<tr>
<td width="50%" valign="top"><h3>タブレット</h3>ページは4列に広がり、ウィジェットは広さを生かして大きなグラフを表示します。<br><br><img src="docs/images/ja/tablet.webp" alt="タブレットに4列で表示した「今日」ページ"></td>
<td width="50%" valign="top"><h3>ロック画面</h3>端末がロック画面ウィジェットに対応していれば、一覧にBodyTilesが表示されます。端末を手に取った人には、そのデータが見えます。<br><br><img src="docs/images/ja/lock.webp" alt="タブレットのロック画面に並ぶBodyTilesウィジェットのイメージ図"></td>
</tr>
</table>

> [!NOTE]
> ロック画面の画像は、実際のBodyTilesのウィジェットを組み合わせたイメージ図で、スクリーンショットではありません。対応する端末はメーカーとAndroidのバージョンによって異なり、BodyTilesは対応端末でまだ試していません。

## アプリの中

<table>
<tr>
<td width="20%" align="center"><img src="docs/images/ja/today.png" alt="「今日」ページ"><br><sub><b>今日</b></sub></td>
<td width="20%" align="center"><img src="docs/images/ja/workout.png" alt="ワークアウトページ"><br><sub><b>ワークアウト</b></sub></td>
<td width="20%" align="center"><img src="docs/images/ja/stress.png" alt="ストレスの履歴"><br><sub><b>履歴</b></sub></td>
<td width="20%" align="center"><img src="docs/images/ja/picker.png" alt="ウィジェットの表示内容を選ぶ画面"><br><sub><b>表示内容を選ぶ</b></sub></td>
<td width="20%" align="center"><img src="docs/images/ja/studio.png" alt="ウィジェットスタジオ"><br><sub><b>ウィジェットスタジオ</b></sub></td>
</tr>
</table>

## 自分らしく使える

- **追加するときに選べるウィジェット。** 実際の自分のデータを見ながら、表示する内容を選べます。後からいつでも変更できます。
- **自分だけのページ。** 各データはカードになっていて、移動、サイズ変更、削除、復元ができます。タップすると履歴が開きます。
- **自由なエディター。** 8×8のグリッドと12種類の形。色はライトとダークで別々に設定できます。
- **意味のある色。** ストレス、エネルギー、睡眠スコア、HRVはレベルに応じて色が変わり、レベル名も必ず表示されます。
- **図で見るワークアウト。** 心拍ゾーン、トレーニング効果、ペース、区間、予定のメニュー。
- **共有できるデザイン。** デザインはJSONファイルに書き出せます。含まれるのはレイアウト、色、入力した文字だけで、データやキーは含まれません。
- **4つの言語。** 日本語、英語、アラビア語、簡体字中国語。単位はメートル法とヤード・ポンド法に対応します。

<details>
<summary><b>すべてのデータ</b></summary>

<br>

表示される内容は、お使いのウォッチと、Garmin Connectに記録した内容によって異なります。

| | |
| --- | --- |
| **エネルギーとストレス** | Body Battery、充電量と消費量、ストレスの平均と最高 |
| **睡眠** | スコア、時間、ステージ、昼寝、就寝時刻、必要な睡眠、睡眠中の呼吸と血中酸素 |
| **心臓** | 1日の心拍数、安静時、最高と最低、夜間のHRV |
| **活動** | 歩数、距離、上昇階数、アクティブカロリーと総カロリー、強度分数 |
| **ワークアウト** | 心拍ゾーン、トレーニング効果、ペース、区間、セット、予定のメニュー |
| **からだ** | 血中酸素、呼吸数、体重と体組成、VO₂ max、フィットネス年齢 |
| **毎日の記録** | 水分、食事と栄養、月経周期（オンにするまで非表示） |

</details>

## データの流れ

```mermaid
flowchart LR
  W("ウォッチ") --> G("Garmin Connect")
  G -- "自分のキー" --> B("端末の中のBodyTiles")
  B --> H("ウィジェット")
  B --> P("自分のページ")
  style B fill:#B45309,stroke:#B45309,color:#fff
```

スマートフォンやタブレットがGarminと直接通信します。BodyTilesのサーバー、アカウント、広告、解析はなく、キーは暗号化して端末に保存します。アプリでデータを消去しても、Garminアカウントからは何も削除されません。

## はじめかた

1. 最新リリースから[APKをダウンロード](https://github.com/nasyaldnya/BodyTiles/releases/latest)し、Android 12以降にインストールして、デモデータで試します。[自分でビルド](CONTRIBUTING.md)（英語）することもできます。
2. [Garminのキー設定](https://connect.garmin.com/app/settings/personalApiToken)を開いて **Create Key** を選び、すぐにキーをコピーします。
3. **Garminに接続** にキーを貼り付け、有効期間を選びます。期限の1週間前にアプリがお知らせします。

> [!IMPORTANT]
> キーが表示されるのは一度だけです。健康データを読み取れるキーなので、共有したり、issueに貼り付けたりしないでください。

## 現在の状況

実際のGarminアカウントでの接続は確認済みです。0.3.0で追加したデータは、模擬応答でのみテストしています。アプリはAndroid 15と16のエミュレーターで、スマートフォンとタブレットのサイズで動作を確認しましたが、対応する全バージョンでは未確認です。他の人が作ったアプリでの個人用キーの扱いについて、Garminの確認はまだ得られていません。キーの作成時に表示される規約をお読みください。詳しくは[計画](docs/IMPLEMENTATION_PLAN.ar.md)（アラビア語）をご覧ください。

---

[プライバシー](PRIVACY.md)（英語） · [ビルドと貢献](CONTRIBUTING.md)（英語） · [変更履歴](CHANGELOG.md)（英語） · [第三者の権利表記](THIRD_PARTY_NOTICES.md)（英語） · [Apache-2.0ライセンス](LICENSE)

<sub>独立したプロジェクトであり、Garminとの提携や承認はありません。Garminは権利者の商標です。データは参考用で、医学的な診断ではありません。</sub>
