// Ported to PostcardMotion.swift and PostcardMotion.kt; shared/fixtures/postcard_motion.json pins all three.
/** Lengths are in card widths, angles in radians, time in seconds. x points right, y down, z at the viewer. */
export const POSTCARD_TUNING = {
  aspect: 1.25,
  leanAngle: 0.14,
  tiltFrequency: 10,
  tiltDamping: 0.7,
  homeFrequency: 10,
  homeDamping: 0.55,
  gripFrequency: 60,
  reach: 0.3,
  pressForce: 3,
  lift: 0.07,
  sway: 0.11,
  hoverAngle: 0.018,
  hoverHeight: 0.012,
};
type PostcardTuning = typeof POSTCARD_TUNING;

/** Reduced motion: the card still follows a finger, but never moves by itself or bounces. */
const CALM_TUNING: PostcardTuning = {
  ...POSTCARD_TUNING, leanAngle: 0, tiltDamping: 1, homeDamping: 1, pressForce: 0, sway: 0, hoverAngle: 0, hoverHeight: 0,
};

const MAX_STEP = 1 / 240;
const MAX_FRAME = 1 / 15;
const MAX_ANGLE = 0.4;
const LIFT_DISTANCE = 0.12;

export type PostcardPose = { x: number; y: number; z: number; pitch: number; yaw: number; roll: number };
type Point = { x: number; y: number };
type Grip = { anchor: Point; start: Point; pointer: Point };

const atRest = (): PostcardPose => ({ x: 0, y: 0, z: 0, pitch: 0, yaw: 0, roll: 0 });
const clamp = (value: number, limit: number) => Math.max(-limit, Math.min(limit, value));
const rotate = ({ x, y }: Point, angle: number): Point => ({
  x: x * Math.cos(angle) - y * Math.sin(angle),
  y: x * Math.sin(angle) + y * Math.cos(angle),
});
const spring = (offset: number, velocity: number, frequency: number, damping: number) =>
  frequency * frequency * offset - 2 * damping * frequency * velocity;

/** A stiff card on springs. Touch, mouse and phone tilt only add forces, so any of them can take over mid-swing. */
export class PostcardMotion {
  readonly pose = atRest();
  private readonly velocity = atRest();
  private leaning: Point = { x: 0, y: 0 };
  private grip: Grip | null = null;
  private time = 0;
  private readonly tuning: PostcardTuning;

  constructor(calm = false) {
    this.tuning = calm ? CALM_TUNING : POSTCARD_TUNING;
  }

  /** Turns the face toward a direction, from -1 to 1 on each axis. */
  lean(x: number, y: number) {
    this.leaning = { x: clamp(x, 1), y: clamp(y, 1) };
  }

  /** Points are measured from the card's resting centre. */
  grab(x: number, y: number) {
    const { pose } = this;
    const anchor = rotate({ x: x - pose.x, y: y - pose.y }, -pose.roll);
    this.grip = { anchor, start: { x, y }, pointer: { x, y } };
  }

  drag(x: number, y: number) {
    if (this.grip) this.grip.pointer = { x, y };
  }

  release() {
    this.grip = null;
  }

  advance(seconds: number) {
    const frame = Math.min(seconds, MAX_FRAME);
    const steps = Math.ceil(frame / MAX_STEP);
    for (let i = 0; i < steps; i++) this.step(frame / steps);
  }

  private step(dt: number) {
    const { pose, velocity, tuning, leaning } = this;
    this.time += dt;
    const pull = this.pull();

    const drift = tuning.hoverAngle;
    const yaw = leaning.x * tuning.leanAngle + velocity.x * tuning.sway + drift * Math.sin(this.time * 0.9);
    const pitch = -leaning.y * tuning.leanAngle - velocity.y * tuning.sway + drift * Math.sin(this.time * 1.3 + 1);
    const height = tuning.lift * pull.carried + tuning.hoverHeight * Math.sin(this.time * 1.1);

    const { aspect, tiltFrequency, tiltDamping } = tuning;
    const press = tuning.pressForce * pull.pressed;
    const tilt = (target: number, angle: number, speed: number) =>
      spring(clamp(target, MAX_ANGLE) - angle, speed, tiltFrequency, tiltDamping);

    const acceleration = {
      x: pull.x,
      y: pull.y,
      z: spring(height - pose.z, velocity.z, tiltFrequency, 0.7) - press,
      pitch: tilt(pitch, pose.pitch, velocity.pitch) - (press * pull.arm.y * 12) / (aspect * aspect),
      yaw: tilt(yaw, pose.yaw, velocity.yaw) + press * pull.arm.x * 12,
      roll: tilt(0, pose.roll, velocity.roll) + pull.roll,
    };
    for (const axis of ["x", "y", "z", "pitch", "yaw", "roll"] as const) {
      velocity[axis] += acceleration[axis] * dt;
      pose[axis] += velocity[axis] * dt;
    }
  }

  private pull() {
    const { pose, velocity, tuning, grip } = this;
    if (!grip) {
      const { homeFrequency: frequency, homeDamping: damping } = tuning;
      return {
        x: spring(-pose.x, velocity.x, frequency, damping),
        y: spring(-pose.y, velocity.y, frequency, damping),
        roll: 0, arm: { x: 0, y: 0 }, pressed: 0, carried: 0,
      };
    }
    const arm = rotate(grip.anchor, pose.roll);
    const moved = { x: grip.pointer.x - grip.start.x, y: grip.pointer.y - grip.start.y };
    const distance = Math.hypot(moved.x, moved.y);
    const resistance = tuning.reach / (tuning.reach + distance);
    const wanted = (axis: "x" | "y", armSpeed: number) => spring(
      grip.start[axis] + moved[axis] * resistance - pose[axis] - arm[axis],
      velocity[axis] + armSpeed, tuning.gripFrequency, 1,
    );
    const ax = wanted("x", -velocity.roll * arm.y);
    const ay = wanted("y", velocity.roll * arm.x);

    // The force that gives the held point that acceleration, once the card is free to turn around it.
    const turn = 12 / (1 + tuning.aspect * tuning.aspect);
    const mass = 1 / (1 + turn * (arm.x * arm.x + arm.y * arm.y));
    const along = turn * (arm.x * ax + arm.y * ay);
    const x = mass * (ax + arm.x * along);
    const y = mass * (ay + arm.y * along);
    const carried = Math.min(1, distance / LIFT_DISTANCE);
    return { x, y, roll: turn * (arm.x * y - arm.y * x), arm, pressed: 1 - carried, carried };
  }
}

/** Matte paper lit from the upper right, with its shadows on the page below. Opacities are of the shadow at rest. */
export function postcardLight({ x, y, z, pitch, yaw }: PostcardPose) {
  const height = Math.max(0, z);
  const facing = yaw * 0.6 + pitch * 0.8;
  const shadow = (offset: number, spread: number, opacity: number) => ({
    x: x - offset * 0.6, y: y + offset,
    scaleX: Math.cos(yaw) * spread, scaleY: Math.cos(pitch) * spread,
    opacity,
  });
  return {
    contact: shadow(0.012 + height * 0.2, 1, Math.max(0, 1 - height * 8)),
    cast: shadow(0.045 + height * 0.7, 1 + height * 0.3, 1),
    sheen: { x: 0.264 + yaw * 2.64, y: -0.33 - pitch * 3.3, opacity: Math.max(0, 0.1 + facing * 0.5) },
    shade: Math.max(0, -facing * 0.3),
  };
}
