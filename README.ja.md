<p align="center"><img src="docs/images/icon.png" width="96" alt="GWidgets"></p>
<h1 align="center">GWidgets</h1>
<p align="center">Garminウォッチのデータを表示する、自分でデザインできるAndroidウィジェット。</p>

<p align="center">

[English](README.md) · [العربية](README.ar.md) · [简体中文](README.zh-CN.md) · **日本語**

</p>

<p align="center">
<picture>
<source media="(prefers-color-scheme: dark)" srcset="docs/images/ja/widgets-dark.png">
<img src="docs/images/ja/widgets-light.png" width="760" alt="GWidgetsの8つのウィジェット">
</picture>
</p>

GWidgetsは、あなた専用のAPIキーでGarmin Connectからデータを読み取り、ホーム画面と、自由に並べられるページに表示します。すべてスマートフォンの中だけで動きます。画像はデモデータです。

## できること

<p align="center"><img src="docs/images/ja/today.png" width="19%" alt="「今日」ページ">
<img src="docs/images/ja/workout.png" width="19%" alt="ワークアウトページ">
<img src="docs/images/ja/stress.png" width="19%" alt="ストレスの履歴">
<img src="docs/images/ja/picker.png" width="19%" alt="ウィジェットの表示内容を選ぶ画面">
<img src="docs/images/ja/studio.png" width="19%" alt="ウィジェットスタジオ"></p>

- **追加するときに選べるウィジェット。** エネルギー、血中酸素、心拍数、睡眠などを、実際の自分のデータを見ながら選べます。後からいつでも変更できます。
- **自分だけのページ。** 各データはカードになっていて、移動、サイズ変更、削除、復元ができます。タップすると履歴が開きます。
- **自由なエディター。** 8×8のグリッドと12種類の形。色はライトとダークで別々に設定できます。
- **意味のある色。** ストレス、エネルギー、睡眠スコア、HRVはレベルに応じて色が変わり、レベル名も必ず表示されます。
- **図で見るワークアウト。** 心拍ゾーン、トレーニング効果、ペース、区間、予定のメニュー。
- **完全ローカル。** スマートフォンがGarminと直接通信します。サーバー、アカウント、広告、解析はありません。
- **共有できるデザイン。** デザインはJSONファイルに書き出せます。含まれるのはレイアウト、色、入力した文字だけで、データやキーは含まれません。
- **4つの言語。** 日本語、英語、アラビア語、簡体字中国語。単位はメートル法とヤード・ポンド法に対応します。

## はじめかた

1. 最新リリースから[APKをダウンロード](https://github.com/nasyaldnya/Gwidgets/releases/latest)し、Android 12以降にインストールして、デモデータで試します。[自分でビルド](CONTRIBUTING.md)（英語）することもできます。
2. [Garminのキー設定](https://connect.garmin.com/app/settings/personalApiToken)を開いて「Create Key」を選び、すぐにキーをコピーします。表示されるのは一度だけです。キーは個人用なので、共有しないでください。
3. 「Garminに接続」にキーを貼り付け、有効期間を選びます。期限の1週間前にアプリがお知らせします。

## 現在の状況

実際のGarminアカウントでの接続は確認済みです。0.3.0で追加したデータは、模擬応答でのみテストしています。アプリはAndroid 16のエミュレーターで動作を確認しましたが、対応する全バージョンでは未確認です。他の人が作ったアプリでの個人用キーの扱いについて、Garminの確認はまだ得られていません。キーの作成時に表示される規約をお読みください。詳しくは[計画](docs/IMPLEMENTATION_PLAN.ar.md)（アラビア語）をご覧ください。

[プライバシー](PRIVACY.md)（英語） · [ビルドと貢献](CONTRIBUTING.md)（英語） · [第三者の権利表記](THIRD_PARTY_NOTICES.md)（英語） · [Apache-2.0ライセンス](LICENSE)

独立したプロジェクトであり、Garminとの提携や承認はありません。Garminは権利者の商標です。データは参考用で、医学的な診断ではありません。
