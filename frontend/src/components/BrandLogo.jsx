export default function BrandLogo({ className = 'brand-mark' }) {
  return (
    <>
      <img
        src="/logo-dark.png"
        alt="SkillPulse logo"
        className={`${className} brand-logo-dark`}
      />
      <img
        src="/logo-light.png"
        alt="SkillPulse logo"
        className={`${className} brand-logo-light`}
      />
    </>
  );
}
