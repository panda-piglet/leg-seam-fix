"""
Extended 3D geometric verification for Leg Seam Fix (U3.1).
Covers body, jacket, right_leg, left_leg, right_pants, left_pants, and armor clearance.
Audits 3D SAT separation, exact face-pair coplanarity, projected 2D overlap area,
dihedral crossing angles during stride transitions, D32_FLOAT Reverse-Z depth precision,
and screen-pixel step/gap visibility.
"""

import math

def mat_mul(A, B):
    return [[sum(A[i][k] * B[k][j] for k in range(3)) for j in range(3)] for i in range(3)]

def mat_T(A):
    return [[A[j][i] for j in range(3)] for i in range(3)]

def mv(A, v):
    return [sum(A[i][k] * v[k] for k in range(3)) for i in range(3)]

def vadd(a, b): return [a[i] + b[i] for i in range(3)]
def vsub(a, b): return [a[i] - b[i] for i in range(3)]
def vdot(a, b): return sum(a[i] * b[i] for i in range(3))
def vcross(a, b): return [a[1]*b[2]-a[2]*b[1], a[2]*b[0]-a[0]*b[2], a[0]*b[1]-a[1]*b[0]]
def vnorm(a): return math.sqrt(vdot(a, a))

def rot_x(a):
    c, s = math.cos(a), math.sin(a)
    return [[1.0, 0.0, 0.0], [0.0, c, -s], [0.0, s, c]]

def rot_y(a):
    c, s = math.cos(a), math.sin(a)
    return [[c, 0.0, s], [0.0, 1.0, 0.0], [-s, 0.0, c]]

def rot_z(a):
    c, s = math.cos(a), math.sin(a)
    return [[c, -s, 0.0], [s, c, 0.0], [0.0, 0.0, 1.0]]

def rot_zyx(z, y, x):
    return mat_mul(mat_mul(rot_z(z), rot_y(y)), rot_x(x))

class Box:
    def __init__(self, name, pivot, min_xyz, size_xyz, grow_xyz, rot_zyx_rad=(0.0, 0.0, 0.0)):
        self.name = name
        self.pivot = list(pivot)
        self.min_local = [min_xyz[i] - grow_xyz[i] for i in range(3)]
        self.max_local = [min_xyz[i] + size_xyz[i] + grow_xyz[i] for i in range(3)]
        self.R = rot_zyx(*rot_zyx_rad)

    def center_world(self):
        c_loc = [0.5 * (self.min_local[i] + self.max_local[i]) for i in range(3)]
        return vadd(self.pivot, mv(self.R, c_loc))

    def half_extents(self):
        return [0.5 * (self.max_local[i] - self.min_local[i]) for i in range(3)]

    def world_pt(self, u, v, w):
        return vadd(self.pivot, mv(self.R, [u, v, w]))

    def corners_world(self):
        xs = [self.min_local[0], self.max_local[0]]
        ys = [self.min_local[1], self.max_local[1]]
        zs = [self.min_local[2], self.max_local[2]]
        return [self.world_pt(x, y, z) for x in xs for y in ys for z in zs]

    def faces_world(self):
        """Returns 6 faces: (face_name, outward_normal_world, 4_vertices_ccw_world)."""
        x0, y0, z0 = self.min_local
        x1, y1, z1 = self.max_local
        # Local outward normals & quads (Y down, front=-Z)
        defs = [
            ("FRONT(-Z)", (0, 0, -1), [(x0,y0,z0), (x1,y0,z0), (x1,y1,z0), (x0,y1,z0)]),
            ("BACK(+Z)",  (0, 0, +1), [(x0,y0,z1), (x0,y1,z1), (x1,y1,z1), (x1,y0,z1)]),
            ("RIGHT(-X)", (-1, 0, 0), [(x0,y0,z0), (x0,y1,z0), (x0,y1,z1), (x0,y0,z1)]),
            ("LEFT(+X)",  (+1, 0, 0), [(x1,y0,z0), (x1,y0,z1), (x1,y1,z1), (x1,y1,z0)]),
            ("TOP(-Y)",   (0, -1, 0), [(x0,y0,z0), (x0,y0,z1), (x1,y0,z1), (x1,y0,z0)]),
            ("BOT(+Y)",   (0, +1, 0), [(x0,y1,z0), (x1,y1,z0), (x1,y1,z1), (x0,y1,z1)]),
        ]
        out = []
        for fname, n_loc, verts_loc in defs:
            n_w = mv(self.R, list(n_loc))
            verts_w = [self.world_pt(*p) for p in verts_loc]
            out.append((fname, n_w, verts_w))
        return out

def obb_sat(b1: Box, b2: Box):
    c1, c2 = b1.center_world(), b2.center_world()
    t = vsub(c2, c1)
    e1, e2 = b1.half_extents(), b2.half_extents()
    A = [[b1.R[r][c] for r in range(3)] for c in range(3)]
    B = [[b2.R[r][c] for r in range(3)] for c in range(3)]
    axes = list(A) + list(B)
    for a in A:
        for b in B:
            cr = vcross(a, b)
            n = vnorm(cr)
            if n > 1e-10:
                axes.append([cr[i] / n for i in range(3)])
    max_sep = -1e9
    for axis in axes:
        proj_t = abs(vdot(t, axis))
        r1 = sum(e1[i] * abs(vdot(A[i], axis)) for i in range(3))
        r2 = sum(e2[i] * abs(vdot(B[i], axis)) for i in range(3))
        sep = proj_t - (r1 + r2)
        if sep > max_sep:
            max_sep = sep
    return max_sep

def poly_area_2d(pts):
    if len(pts) < 3:
        return 0.0
    s = 0.0
    for i in range(len(pts)):
        x1, y1 = pts[i]
        x2, y2 = pts[(i + 1) % len(pts)]
        s += x1 * y2 - x2 * y1
    return 0.5 * abs(s)

def ensure_ccw(pts):
    s = 0.0
    for i in range(len(pts)):
        x1, y1 = pts[i]
        x2, y2 = pts[(i + 1) % len(pts)]
        s += x1 * y2 - x2 * y1
    return pts if s >= 0 else list(reversed(pts))

def clip_poly_2d(subject, clip):
    """Sutherland-Hodgman convex polygon intersection in 2D."""
    output = ensure_ccw(list(subject))
    clip = ensure_ccw(list(clip))
    for i in range(len(clip)):
        a = clip[i]
        b = clip[(i + 1) % len(clip)]
        inp = output
        output = []
        if not inp:
            break
        def inside(p):
            return (b[0] - a[0]) * (p[1] - a[1]) - (b[1] - a[1]) * (p[0] - a[0]) >= -1e-12
        def intersect(p1, p2):
            dc = (a[0] - b[0], a[1] - b[1])
            dp = (p1[0] - p2[0], p1[1] - p2[1])
            n1 = a[0] * b[1] - a[1] * b[0]
            n2 = p1[0] * p2[1] - p1[1] * p2[0]
            denom = dc[0] * dp[1] - dc[1] * dp[0]
            if abs(denom) < 1e-15:
                return p2
            return ((n1 * dp[0] - n2 * dc[0]) / denom, (n1 * dp[1] - n2 * dc[1]) / denom)
        s_pt = inp[-1]
        for e_pt in inp:
            if inside(e_pt):
                if not inside(s_pt):
                    output.append(intersect(s_pt, e_pt))
                output.append(e_pt)
            elif inside(s_pt):
                output.append(intersect(s_pt, e_pt))
            s_pt = e_pt
    return output

def project_to_basis(pts, origin, n):
    """Project 3D points onto 2D orthonormal basis of plane (origin, n)."""
    ref = [1.0, 0.0, 0.0] if abs(n[0]) < 0.9 else [0.0, 1.0, 0.0]
    u = vcross(n, ref)
    un = vnorm(u)
    u = [x / un for x in u]
    v = vcross(n, u)
    out = []
    for p in pts:
        d = vsub(p, origin)
        out.append((vdot(d, u), vdot(d, v)))
    return out

def build_player_boxes(mode, waist_z_eps=0.0, pose_name="Standing"):
    """
    Build the 6 torso+leg boxes for a given mode and pose.
    Modes: 'vanilla', 'c1b', 'c1b+w1'
    """
    eb = 0.002
    ep = 0.0005

    # Pose angles: body_rot_zyx, body_y_off, leg_z_off, r_rot_zyx, l_rot_zyx
    duck = 0.005 if mode == "vanilla" else 0.0
    body_rot = (0.0, 0.0, 0.0)
    body_y = 0.0
    leg_z = 0.0
    if pose_name == "Standing":
        r_rot = (duck, duck, 0.0)
        l_rot = (-duck, -duck, 0.0)
    elif pose_name == "Walk_mid":
        r_rot = (duck, duck, 0.5)
        l_rot = (-duck, -duck, -0.5)
    elif pose_name == "Sprint_max":
        r_rot = (duck, duck, 1.4)
        l_rot = (-duck, -duck, -1.4)
    elif pose_name == "Sneak_idle":
        body_rot = (0.0, 0.0, 0.5)
        body_y = 3.2
        leg_z = 4.0
        r_rot = (duck, duck, 0.0)
        l_rot = (-duck, -duck, 0.0)
    elif pose_name == "Sneak_walk":
        body_rot = (0.0, 0.0, 0.5)
        body_y = 3.2
        leg_z = 4.0
        r_rot = (duck, duck, 0.6)
        l_rot = (-duck, -duck, -0.6)
    elif pose_name == "Swim":
        r_rot = (duck, duck, 0.3)
        l_rot = (-duck, -duck, -0.3)
    elif pose_name == "Riding":
        r_rot = (0.07853982, math.pi / 10.0, -1.4137167)
        l_rot = (-0.07853982, -math.pi / 10.0, -1.4137167)
    else:
        raise ValueError(pose_name)

    body = Box("body", (0.0, body_y, 0.0), (-4.0, 0.0, -2.0), (8.0, 12.0, 4.0), (0.0, 0.0, 0.0), body_rot)
    jacket = Box("jacket", (0.0, body_y, 0.0), (-4.0, 0.0, -2.0), (8.0, 12.0, 4.0), (0.25, 0.25, 0.25), body_rot)

    if mode == "vanilla":
        r_leg = Box("right_leg", (-1.9, 12.0, leg_z), (-2.0, 0.0, -2.0), (4.0, 12.0, 4.0), (0.0, 0.0, 0.0), r_rot)
        l_leg = Box("left_leg",  (+1.9, 12.0, leg_z), (-2.0, 0.0, -2.0), (4.0, 12.0, 4.0), (0.0, 0.0, 0.0), l_rot)
        r_pants = Box("right_pants", (-1.9, 12.0, leg_z), (-2.0, 0.0, -2.0), (4.0, 12.0, 4.0), (0.25, 0.25, 0.25), r_rot)
        l_pants = Box("left_pants",  (+1.9, 12.0, leg_z), (-2.0, 0.0, -2.0), (4.0, 12.0, 4.0), (0.25, 0.25, 0.25), l_rot)
    else:
        gz = 0.25 - (waist_z_eps if mode == "c1b+w1" else 0.0)
        # C1b UV-preserving derived values
        rb_gx = (3.9 - eb - 4.0) * 0.5
        rb_mx = (-2.0 + (1.9 - eb)) * 0.5 - 2.0
        lb_mx = (-(1.9 - eb) + 2.0) * 0.5 - 2.0
        rp_gx = (4.15 - ep - 4.0) * 0.5
        rp_mx = (-2.25 + (1.9 - ep)) * 0.5 - 2.0
        lp_mx = (-(1.9 - ep) + 2.25) * 0.5 - 2.0

        r_leg = Box("right_leg", (-1.9, 12.0, leg_z), (rb_mx, 0.0, -2.0), (4.0, 12.0, 4.0), (rb_gx, 0.0, 0.0), r_rot)
        l_leg = Box("left_leg",  (+1.9, 12.0, leg_z), (lb_mx, 0.0, -2.0), (4.0, 12.0, 4.0), (rb_gx, 0.0, 0.0), l_rot)
        r_pants = Box("right_pants", (-1.9, 12.0, leg_z), (rp_mx, 0.0, -2.0), (4.0, 12.0, 4.0), (rp_gx, 0.25, gz), r_rot)
        l_pants = Box("left_pants",  (+1.9, 12.0, leg_z), (lp_mx, 0.0, -2.0), (4.0, 12.0, 4.0), (rp_gx, 0.25, gz), l_rot)

    return [body, jacket, r_leg, l_leg, r_pants, l_pants]

def audit_coplanar_pairs(boxes, max_angle_deg=1.0, max_dist_mu=0.05):
    """
    Audits all unordered pairs of boxes and all 36 face pairs per box pair.
    Reports every parallel/near-parallel face pair with positive 2D projected overlap area.
    """
    findings = []
    for i in range(len(boxes)):
        for j in range(i + 1, len(boxes)):
            b1, b2 = boxes[i], boxes[j]
            f1s = b1.faces_world()
            f2s = b2.faces_world()
            for fn1, n1, v1 in f1s:
                for fn2, n2, v2 in f2s:
                    dot = max(-1.0, min(1.0, vdot(n1, n2)))
                    ang_same = math.degrees(math.acos(abs(dot)))
                    if ang_same > max_angle_deg:
                        continue
                    facing = "SAME" if dot > 0 else "OPPOSITE"
                    # Perpendicular distance from v2 vertices to plane of f1
                    dists = [abs(vdot(vsub(p, v1[0]), n1)) for p in v2]
                    d_min, d_max = min(dists), max(dists)
                    if d_min > max_dist_mu:
                        continue
                    # 2D overlap area projected onto f1 plane
                    p1_2d = project_to_basis(v1, v1[0], n1)
                    p2_2d = project_to_basis(v2, v1[0], n1)
                    inter = clip_poly_2d(p1_2d, p2_2d)
                    area = poly_area_2d(inter)
                    if area <= 1e-6:
                        continue
                    if ang_same < 1e-4 and d_max < 1e-6:
                        kind = "STRICT_COPLANAR"
                    elif d_min < 1e-6:
                        kind = "ANGLED_INTERSECT_NEAR_COPLANAR"
                    else:
                        kind = "PARALLEL_SEPARATED"
                    findings.append((b1.name, fn1, b2.name, fn2, facing, ang_same, d_min, d_max, area, kind))
    return findings

print("=== 1. FULL TORSO + LEG COPLANARITY AUDIT (STANDING POSE) ===")
for label, mode, wz in [
    ("Vanilla 26.4 (rot=±0.005)", "vanilla", 0.0),
    ("C1b current (wz=0.0)",      "c1b",     0.0),
    ("C1b + W1 (wz=0.002)",       "c1b+w1",  0.002),
]:
    print(f"\n--- {label} ---")
    boxes = build_player_boxes(mode, wz, "Standing")
    findings = audit_coplanar_pairs(boxes, max_angle_deg=0.5, max_dist_mu=0.02)
    if not findings:
        print("  (none)")
    for b1, f1, b2, f2, facing, ang, dmin, dmax, area, kind in findings:
        print(f"  {b1}.{f1} vs {b2}.{f2} [{facing}]: angle={ang:.4f}°, dist=[{dmin:.5f}, {dmax:.5f}] mu, area={area:.4f} mu² -> {kind}")

print("\n=== 2. MULTI-POSE AUDIT FOR C1b + W1 (wz=0.002): STRICT_COPLANAR CHECK ===")
for pose in ["Standing", "Walk_mid", "Sprint_max", "Sneak_idle", "Sneak_walk", "Swim", "Riding"]:
    boxes = build_player_boxes("c1b+w1", 0.002, pose)
    findings = audit_coplanar_pairs(boxes, max_angle_deg=0.5, max_dist_mu=0.01)
    strict = [f for f in findings if f[9] == "STRICT_COPLANAR"]
    print(f"  {pose:<12}: total_near={len(findings)}, strict_coplanar={len(strict)}")
    for f in strict:
        print(f"    STRICT: {f[0]}.{f[1]} vs {f[2]}.{f[3]} [{f[4]}], area={f[8]:.4f} mu²")

print("\n=== 3. W1 CANDIDATE WAIST_DEPTH_EPSILON COMPARISON ===")
# Compare 0.0005, 0.001, 0.002, 0.004 mu
unit_blk = 0.9375 / 16.0
near = 0.05
fov_rad = math.radians(70.0)
def ulp32_mu(dist_blk):
    d = near / dist_blk
    exp = math.floor(math.log2(d))
    ulp = 2.0 ** (exp - 23)
    return (ulp * (dist_blk ** 2) / near) / unit_blk

ulp_5 = ulp32_mu(5.0)
ulp_16 = ulp32_mu(16.0)
ulp_64 = ulp32_mu(64.0)
ulp_gui = 0.000034  # ortho [-1000,1000] D32F at scale~3.5 px/mu

print(f"{'wz (mu)':>8} | {'pants growZ':>11} | {'5blk ULPx':>10} | {'64blk ULPx':>10} | {'GUI ULPx':>9} | {'Cross xRot(deg)':>15} | {'1080p@1blk':>10} | {'4K@0.5blk':>10}")
print("-" * 102)
for wz in [0.0005, 0.001, 0.002, 0.004]:
    # Crossing xRot where pants front at v=+0.25 (bottom of jacket) reaches Z=-2.25:
    # z_front(v=+0.25) = -(2.25 - wz)*cos(a) - 0.25*sin(a) = -2.25
    # Solve by simple scan
    cross_a = None
    for k in range(1, 5000):
        a = k * 1e-5
        zf = -(2.25 - wz) * math.cos(a) - 0.25 * math.sin(a)
        if zf <= -2.25:
            cross_a = math.degrees(a)
            break
    px_1080_1 = (1080 / (2.0 * 1.0 * math.tan(fov_rad / 2.0))) * unit_blk * wz
    px_4k_05  = (2160 / (2.0 * 0.5 * math.tan(fov_rad / 2.0))) * unit_blk * wz
    print(f"{wz:8.4f} | {0.25 - wz:11.4f} | {wz/ulp_5:9.1f}x | {wz/ulp_64:9.1f}x | {wz/ulp_gui:8.1f}x | {cross_a:14.3f}° | {px_1080_1:8.3f}px | {px_4k_05:8.3f}px")

print("\n=== 4. ARMOR CLEARANCE & LEG SAT RE-VERIFICATION FOR C1b + W1 (wz=0.002) ===")
for pose in ["Standing", "Walk_mid", "Sprint_max", "Sneak_idle", "Sneak_walk", "Swim", "Riding"]:
    boxes = build_player_boxes("c1b+w1", 0.002, pose)
    _, _, r_leg, l_leg, r_pants, l_pants = boxes
    sat_b = obb_sat(r_leg, l_leg)
    sat_p = obb_sat(r_pants, l_pants)
    sat_x = obb_sat(r_leg, l_pants)
    # Check leggings clearance (vanilla grow=0.4, rot=±0.005 except riding)
    if pose == "Riding":
        arot = (0.07853982, math.pi / 10.0, -1.4137167)
        lz = 0.0
    else:
        xr = r_leg.R  # extract xRot from pose
        x_map = {"Standing": 0.0, "Walk_mid": 0.5, "Sprint_max": 1.4, "Sneak_idle": 0.0, "Sneak_walk": 0.6, "Swim": 0.3}
        arot = (0.005, 0.005, x_map[pose])
        lz = 4.0 if "Sneak" in pose else 0.0
    ra = Box("leggings", (-1.9, 12.0, lz), (-2.0, 0.0, -2.0), (4.0, 12.0, 4.0), (0.4, 0.4, 0.4), arot)
    RT = mat_T(ra.R)
    pts_a = [mv(RT, vsub(p, ra.pivot)) for p in r_pants.corners_world()]
    min_clr = min(
        min(p[0] for p in pts_a) - ra.min_local[0],
        ra.max_local[0] - max(p[0] for p in pts_a),
        min(p[2] for p in pts_a) - ra.min_local[2],
        ra.max_local[2] - max(p[2] for p in pts_a),
        min(p[1] for p in pts_a) - ra.min_local[1],
        ra.max_local[1] - max(p[1] for p in pts_a),
    )
    print(f"  {pose:<12}: Base_SAT={sat_b:+.5f}, Pants_SAT={sat_p:+.5f}, Cross_SAT={sat_x:+.5f}, Leggings_minClr={min_clr:+.4f}")
