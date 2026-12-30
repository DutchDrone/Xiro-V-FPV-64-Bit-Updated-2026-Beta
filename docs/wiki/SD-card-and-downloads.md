# SD card and downloads

Open the **SD** tab. The app asks the camera for the file list (`cmd=3015`) and free space.

## Thumbnails

Each row loads a thumbnail when no download is running. Tap a thumbnail to open a larger preview (screennail). If a thumb fails, the row shows the error or *Loading thumbnail…*.

## Downloads

Tap **Download**. Only one download runs at a time. Progress, speed, and **Cancel download** appear while it runs.

Saved locations (`MediaStoreSaver`):

- Videos → `Movies/XIRO V`
- Photos → `Pictures/XIRO V`

The older Camera tools screen still labels a download button *Download to DCIM/XIRO*; the saver paths above are what the code writes.

### Resumable downloads

If a download stops, the SD tab can show a paused partial file with **Resume** and **Delete**. Resume uses HTTP Range and a `.part` file. The app publishes the file only when the size matches; otherwise it keeps the partial file.

Stay on the drone Wi-Fi until the download finishes. Top speed is limited by the Xplorer V Wi-Fi link and the SD card.

## Format = microSD only

**Format SD** is shown only in **Advanced** mode.

1. Stop recording.
2. Tap **Format SD**.
3. Read the warning, tick *I understand all files will be erased*, then confirm.

The dialog states that this uses `cmd=3010&par=1` and **never formats internal flash**. Format is disabled while recording, while the camera is disconnected, or while another action is busy.

`par=0` (internal NAND/SPI flash) is never sent.
