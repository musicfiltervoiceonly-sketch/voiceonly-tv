/* Single-file release & domain configuration for Music Filter TV website.
 * Update version, versionCode, and apkSha256 when cutting a new release. */
window.VOICEONLY_CONFIG = {
  version: "2.3.3",
  versionCode: 10,
  domain: "musicfilter.org",
  supportEmail: "support@musicfilter.org",
  instagramHandle: "@musicfilter.voiceonly",
  instagramUrl: "https://www.instagram.com/musicfilter.voiceonly/",
  githubOrg: "musicfiltervoiceonly-sketch",
  githubRepo: "voiceonly-tv",
  apkFilename: "MusicFilter-TV-v2.3.3.apk",
  apkSha256: "8d2b97d53c1be790f2dc82bd0cf07527de887b338696af1e897b6a7b45d8b0a2",
  usbKitFilename: "MusicFilter-TV-v2.3.3-USB-Kit.zip",
  signingFingerprint: "3F:CF:42:6F:CB:DC:8E:29:5D:E7:9C:78:6E:2E:9B:B7:9A:31:63:C5:9D:70:05:CA:B5:3B:4B:E1:C9:3A:73:0B",
  get repoUrl() {
    return "https://github.com/" + this.githubOrg + "/" + this.githubRepo;
  },
  get issuesUrl() {
    return this.repoUrl + "/issues/new/choose";
  },
  get discussionsUrl() {
    return this.repoUrl + "/discussions";
  },
  get supportMailto() {
    return "mailto:" + this.supportEmail +
      "?subject=Music%20Filter%20TV%20Support" +
      "&body=TV%20Brand%20%26%20Model%3A%20%0AAndroid%20TV%20%2F%20Google%20TV%20Version%3A%20%0AWhat%20happened%3A%20%0A";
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
  get shortDisplayUrl() {
    return this.domain + "/apk";
  },
  get shortApkUrl() {
    return "https://" + this.domain + "/apk";
  }
};
