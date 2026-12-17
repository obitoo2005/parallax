"""Prints the centre "x y" of the first on-screen node whose text or description contains the argument."""
import re
import sys
import xml.etree.ElementTree as ET

needle = sys.argv[2].lower()
root = ET.parse(sys.argv[1]).getroot()
for node in root.iter("node"):
    label = (node.get("text") or "") + " " + (node.get("content-desc") or "")
    if needle in label.lower():
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds", "")))
        print((x1 + x2) // 2, (y1 + y2) // 2)
        sys.exit(0)
sys.exit(1)
