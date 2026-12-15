# Terms of Use for Free optiCLOUD Accounts

**Draft of 2026-12-15 – a proposal, to be reviewed by a lawyer before it is used.** Items in [brackets] are to be filled in or decided.

## 1. Scope

These terms apply to free accounts of optiCLOUD, the IoT platform of optiMEAS GmbH, [address], Germany ("optiMEAS", "we"). A free account is created by signing up in the web application or in the app optiCLOUD Sensor. Paid use of optiCLOUD is governed by separate contracts.

## 2. The free account

1. With the sign-up we create a tenant of your own and a user with administrator rights in it. Each e-mail address can hold one free account.
2. The account becomes active when you confirm your e-mail address with the link we send you and set a password. An account that is not activated within 7 days is deleted.
3. A free account is meant for trying and evaluating optiCLOUD. It is not meant for productive or safety-relevant use.

## 3. Limits

1. A free tenant may connect up to 3 phones with the app optiCLOUD Sensor and up to 2 other devices, [for example Raspberry Pi devices with optiMEAS SmartCore].
2. Data is kept for 2 months and is then deleted step by step.
3. We may change these limits with a notice of at least 30 days by e-mail. [Further limits on the number of data points, requests, or storage, if needed.]

## 4. Your duties

1. You keep your password secret and use the account only yourself or within your organization.
2. You send only data you are allowed to send. Do not send data of other persons without a legal basis, and no special categories of personal data, for example health data, unless the app explicitly offers it.
3. Do not misuse the service: no attacks, no load beyond normal use, no attempts to reach data of other tenants, no automated creation of accounts.

## 5. Availability and support

The free service is provided as it is. We aim for high availability but give no guarantee. Free accounts have no claim to support; questions can be sent to [info@optimeas.ch].

## 6. Ending the account

1. You can delete your account at any time in the web application or in the app. This deletes the tenant, its users, devices, dashboards, and all data, and cannot be undone.
2. We delete a free tenant that has had no sign-in and no data from devices for 12 months. We warn you by e-mail 30 and 7 days before.
3. We may block or delete an account at once if it is misused or these terms are seriously violated.
4. We may end the free offer as a whole with a notice of at least 60 days by e-mail.

## 7. Liability

We are liable without limitation for intent and gross negligence, for injury to life, body, or health, and under the German Product Liability Act. Otherwise our liability for a free service is excluded [as far as the law allows; wording per §§ 521, 599 BGB to be checked].

## 8. Privacy

How we process personal data is described in our privacy policy: [https://www.optimeas.ch/en/datenschutz/]. The controller of the free offer is optiMEAS GmbH.

## 9. Changes to these terms

We tell you about changes by e-mail at least 30 days before they take effect. If you do not object within this time, the changed terms apply; we point this out in the e-mail. If you object, you can delete your account.

## 10. Final provisions

German law applies, without the UN Convention on Contracts for the International Sale of Goods. [Place of jurisdiction for merchants: seat of optiMEAS GmbH.] If a provision is invalid, the others remain valid.

---

**Notes for the implementation in optiCLOUD:**

- The sign-up form of the web application and the app link these terms and the privacy policy; the user agrees with a checkbox. optiCLOUD stores the version of the terms and the time of consent with the user.
- The terms are served at a fixed public address, for example `/terms/free` on the web application, in English and German, so that the app can link them.
- The text is kept in the optiCLOUD repository; a change gets a new version number.
