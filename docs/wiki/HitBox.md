# HitBox

HitBox is optional **on-device** object detection. It draws boxes on the live Fly preview. It runs only after live video exists. Default: **Off**.

Turn it on from **Options → HitBox**, or tap the HitBox icon on the left of the Fly HUD.

## Models

Set in Advanced: **Options → HitBox settings → Model**.

| Chip | Asset | Input | Size | Typical time (as labelled in the app) |
| --- | --- | --- | --- | --- |
| **Fast (Lite0)** — default | `efficientdet_lite0_int8.tflite` | 320×320 | 4.4 MB | ~37 ms |
| **Sharp (Lite2)** | `efficientdet_lite2_int8.tflite` | 448×448 | 7.5 MB | ~71 ms |

The app labels Lite2 as sharper on small/distant objects (COCO AP 34% vs Lite0 25.7%). Those figures are the labels in `HitBoxModel.kt`.

## Settings and defaults

Simple mode: On/Off and **Color** only.

Advanced **HitBox settings**:

| Setting | Choices | Default |
| --- | --- | --- |
| Color | Green, Yellow, Cyan, Red, Orange, White | Green |
| Box style | Corners, Full | Full |
| Line width | Thin (1.5 dp), Normal (2.5 dp), Thick (4 dp) | Normal |
| Labels | Box only, Name, Name + % | Name + % |
| Center dot | On / Off | Off |
| Model | Fast (Lite0), Sharp (Lite2) | Lite0 |
| Confidence | 35%, 50%, 65%, 80% | 50% |
| Categories | All, People, Vehicles, Animals | All |
| Max boxes | 3, 5, 10 | 5 |
| Speed | Eco (~2 fps), Normal (~5 fps), Smooth (~10 fps) | Normal (~5 fps) |
| Person alert | On / Off | Off |
| Tap to highlight | On / Off | On |

A live preview card on the HitBox settings screen shows the current style.

**Person alert** speaks *Person detected* / *Persoon in beeld* when a person newly appears, with a 20 s cooldown.

HitBox uses extra battery and CPU. Leave it Off if you do not need it.
