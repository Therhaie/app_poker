# Spin Replay

Use this app to review recordings of a single three-player Texas Hold’em table. Analysis runs on the phone after capture. The camera records silent video. Use only material you have permission to record.

## First scan

1. Choose **Photo** or **Video** and use the camera or gallery. **Try a sample table** is available in Photo mode.
2. Keep the table in a fixed position with your seat at the bottom. For new layouts the app uses visible numbers and card ranks to refine an initial three-seat template. A video can start on a blank frame. Move the reference slider to a clear deal and press **Auto-align**.
3. Select **Whole table** and drag from the top left to the bottom right of the play area if it fills only part of the frame. This resets all boxes relative to that area. Then use **Auto-align**. Choose each individual field from the drop-down. Tap to center it or drag a new rectangle. Keep player names out of stack boxes. Include the rank and suit in each card box. A light face with the rank above the suit works best.
4. Choose the four-color setting only for red hearts, blue diamonds, green clubs and black spades. Name the layout and press **Save layout & scan**. Using an existing name updates that local profile. Replays keep their original layout.
5. Check every reading against the image. Tap the image to enlarge it. Empty fields can be filled manually. Enter cards like As or 10h. Save corrections before changing snapshots.

## Video and range

The timeline samples every two seconds, increasing the interval to keep the initial pass at 240 frames or fewer. Use **Play**, pause the clip and select **Scan moment** to add a missed snapshot. Short events can fall between frames. Moving the phone or resizing the poker window can invalidate the saved positions.

Mark one snapshot per deal with **Add hand to range**. Position and first preflop action are manual. Marking two different frames of the same deal counts it twice. The grid counts marked hands only. Tap a cell to revisit a hand. A snapshot cannot recover earlier betting actions, hidden cards or unseen deals.

## Storage

Profiles are saved locally. Choose a folder before saving a new or changed layout to also write a versioned JSON copy there. Use **Import JSON** to restore a profile, including on another phone. JSON contains the profile name, normalized boxes and deck setting. A folder backed by a cloud provider may sync these files.

Media and replay data stay in app-private storage. Deleting a replay removes its local media, snapshots and range entries. Original gallery files and exported layouts are unaffected. Camera captures have no separate gallery copy. Uninstalling clears local replays.
