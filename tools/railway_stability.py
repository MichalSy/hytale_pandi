"""Measure the cart's rear panel against its first frame on the straight Kiko course."""
import argparse
from collections import Counter

import cv2


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("video", help="Full-resolution third-person /gerade run with no mouse movement")
    parser.add_argument("--center", type=float, default=.456, help="Panel center as fraction of frame width")
    parser.add_argument("--top", type=float, default=.816, help="Top edge of the panel as fraction of frame height")
    args = parser.parse_args()
    cap = cv2.VideoCapture(args.video)
    try:
        ok, first = cap.read()
        if not ok:
            parser.error("Cannot open the first video frame")
        height, width = first.shape[:2]
        x1, x2 = round((args.center - .028) * width), round((args.center + .028) * width)
        y1, y2 = round(args.top * height), round((args.top + .057) * height)
        radius = max(1, round(height / 16))
        if min(x1, y1, width - x2, height - y2) < radius:
            parser.error("Panel too close to the frame boundary")
        panel = cv2.cvtColor(first[y1:y2, x1:x2], cv2.COLOR_BGR2GRAY)
        offsets = Counter()
        minimum = 1.
        frame = first
        while ok:
            area = frame[y1-radius:y2+radius, x1-radius:x2+radius]
            scores = cv2.matchTemplate(cv2.cvtColor(area, cv2.COLOR_BGR2GRAY), panel, cv2.TM_CCOEFF_NORMED)
            _, score, _, (x, y) = cv2.minMaxLoc(scores)
            minimum = min(minimum, score)
            offsets[x - radius, y - radius] += 1
            ok, frame = cap.read()
        print(f"{width} x {height}, {offsets.total()} frames, minimum correlation {minimum:.3f}")
        print("Pixel offsets (dx, dy) and frame counts", offsets.most_common())
        if minimum < .8 or any(max(abs(x), abs(y)) == radius for x, y in offsets):
            raise SystemExit("Unreliable match. Check the framing, camera angle and panel location.")
    finally:
        cap.release()


if __name__ == "__main__":
    main()
