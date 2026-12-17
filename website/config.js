/* Single-file release & domain configuration for Voice Only TV website.
 * Update DOMAIN, GITHUB_ORG, and DOWNLOADER_CODE once your public repo, domain,
 * and AFTVnews Downloader short code are created. */
window.VOICEONLY_CONFIG = {
  version: "2.0",
  versionCode: 4,
  domain: "musicfilter.org",
  githubOrg: "musicfiltervoiceonly-sketch",
  githubRepo: "voiceonly-tv",
  downloaderCode: "PENDING", // Replace with your 6-digit go.aftvnews.com code pointing to https://<domain>/apk
  apkFilename: "VoiceOnly-TV-v2.0.apk",
  apkSha256: "db4c45ca6b2f8f4655601cbbc86cc56b7762e36d5dfa41abd7449f8568874a2f",
  usbKitFilename: "VoiceOnly-TV-v2.0-USB-Kit.zip",
  signingFingerprint: "3F:CF:42:6F:CB:DC:8E:29:5D:E7:9C:78:6E:2E:9B:B7:9A:31:63:C5:9D:70:05:CA:B5:3B:4B:E1:C9:3A:73:0B",
  get repoUrl() {
    return "https://github.com/" + this.githubOrg + "/" + this.githubRepo;
  },
  get releaseBaseUrl() {
    return this.repoUrl + "/releases/download/v" + this.version;
  },
  get apkUrl() {
    return this.releaseBaseUrl + "/" + this.apkFilename;
  },
  get usbKitUrl() {
    return this.releaseBaseUrl + "/" + this.usbKitFilename;
  },
  get shortApkUrl() {
    return "https://" + this.domain + "/apk";
  }
};
