"""Binary format of the pinch model read by PinchModel.kt.

Little-endian:
  b'PNCH', u8 version (1), f64 baseline, u16 tree count
  per tree: u16 node count, then per node:
    u8 feature index, 255 = leaf
    internal node: f64 threshold, u16 left, u16 right
    leaf:          f32 value

Usage: python3 tools/pinch_bin.py model.txt app/src/main/assets/pinch_model.bin
converts the old text model (one node per line: is_leaf feature threshold left right value).
"""
import struct
import sys

LEAF = 255


def write(path, baseline, trees):
    """trees: list of node lists, node = (is_leaf, feature, threshold, left, right, value)."""
    out = bytearray(b'PNCH')
    out += struct.pack('<BdH', 1, baseline, len(trees))
    for nodes in trees:
        out += struct.pack('<H', len(nodes))
        for is_leaf, feature, threshold, left, right, value in nodes:
            if is_leaf:
                out += struct.pack('<Bf', LEAF, value)
            else:
                assert feature < LEAF and left < 65536 and right < 65536
                out += struct.pack('<BdHH', feature, threshold, left, right)
    with open(path, 'wb') as f:
        f.write(out)
    return len(out)


def read_text(path):
    with open(path) as f:
        head = f.readline().split()
        baseline, count = float(head[0]), int(head[1])
        trees = []
        for _ in range(count):
            n = int(f.readline())
            nodes = []
            for _ in range(n):
                p = f.readline().split()
                nodes.append((p[0] == '1', int(p[1]), float(p[2]), int(p[3]), int(p[4]), float(p[5])))
            trees.append(nodes)
    return baseline, trees


if __name__ == '__main__':
    baseline, trees = read_text(sys.argv[1])
    size = write(sys.argv[2], baseline, trees)
    print(f'{len(trees)} trees, {sum(map(len, trees))} nodes, {size} bytes')
