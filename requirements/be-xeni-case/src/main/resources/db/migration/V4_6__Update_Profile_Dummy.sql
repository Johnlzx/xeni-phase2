UPDATE legalcase.profile_schemas
SET dummy_data = e'{
  "familyDetails": {
    "hasSpouse": false,
    "hasParents": false,
    "hasPartner": false,
    "hasChildren": false,
    "hasOtherFamilyInUK": false,
    "hasPreviousPartnerships": false
  },
  "travelHistory": {
    "ukVisits": [
      {
        "country": "United Kingdom",
        "exitDate": "2023-10-25",
        "visaType": "Standard Visitor visa",
        "entryDate": "2023-10-10",
        "reasonForVisit": "Tourism"
      }
    ],
    "otherCountries": [
      {
        "country": "Italy",
        "exitDate": "2024-07-25",
        "entryDate": "2024-07-15",
        "reasonForVisit": "Tourism"
      }
    ],
    "hasTravelledLast10Years": true
  },
  "qualifications": {
    "phdDetails": {
      "hasRelevantPhD": false
    }
  },
  "currentUKStatus": {
    "hasCurrentLeave": false
  },
  "personalDetails": {
    "sex": "Female",
    "title": "Ms",
    "givenName": "Elif",
    "familyName": "Kaya",
    "otherNames": [],
    "dateOfBirth": "1996-05-22",
    "nationality": "Turkish",
    "placeOfBirth": "Istanbul",
    "hasOtherNames": false,
    "countryOfBirth": "Turkey",
    "otherNationalities": [],
    "relationshipStatus": "Single",
    "fullNameAsOnPassport": "Elif Kaya",
    "hasOtherNationalities": false
  },
  "ukAccommodation": {
    "hasAccommodationArranged": false
  },
  "financialDetails": {
    "publicFunds": {
      "hasReceived": false,
      "receivedSince2021": false
    },
    "nationalInsuranceNumber": {
      "hasNumber": false
    },
    "maintenanceCertification": {
      "isCertifiedByCompany": true,
      "isFamilyCertifiedByCompany": false
    }
  },
  "healthAndMedical": {
    "tuberculosisTest": {
      "isRequired": false,
      "hasLivedInRequiredCountry": false
    },
    "ukMedicalHistory": {
      "hasReceivedTreatment": false
    }
  },
  "familyApplication": {
    "willOthersApply": false,
    "isJoiningExistingGroup": false,
    "partnerOrChildrenApplying": false
  },
  "identityDocuments": {
    "passport": {
      "issueDate": "2021-11-30",
      "expiryDate": "2031-11-29",
      "passportNumber": "U12345678",
      "issuingAuthority": "Republic of Turkey"
    },
    "nationalIdentityCard": {
      "hasNationalIdCard": false
    },
    "biometricResidencePermit": {
      "hasBRP": false
    }
  },
  "applicationDetails": {
    "visaLength": "5 years",
    "applicationLocation": "Turkey",
    "intendedArrivalDate": "2026-01-01"
  },
  "contactInformation": {
    "primaryEmail": "elif.kaya96@emailservice.com",
    "telephoneType": "Mobile",
    "currentAddress": {
      "city": "Athens",
      "isInUK": false,
      "country": "Greece",
      "postalCode": "34710",
      "dateMovedIn": "2018-06-01",
      "addressLine1": "Leoforos Vasilissis Amalias 1",
      "addressLine2": "105 57 Syntagma",
      "ownershipStatus": "Other",
      "provinceOrState": "Athens",
      "isCurrentAddress": true,
      "ownershipDetails": "Living with parents who own the property"
    },
    "telephoneNumber": "+90 532 123 45 67",
    "confirmationEmail": "elif.kaya96@emailservice.com",
    "interviewLanguage": "English",
    "hasOtherEmailAddresses": false,
    "previousAddressHistory": {
      "previousAddresses": [
        {
          "city": "Istanbul",
          "country": "Turkey",
          "wasInUK": false,
          "dateLeft": "2018-05-31",
          "addressLine1": "Cumhuriyet Sk. No: 12"
        }
      ],
      "hasLivedAtOtherAddress": true
    },
    "hasOtherTelephoneNumbers": false
  },
  "immigrationAdviser": {
    "hasAdviser": false
  },
  "immigrationHistory": {
    "previousUKVisas": {
      "visas": [
        {
          "visaType": "Standard Visitor visa",
          "issueDate": "2023-10-05",
          "expiryDate": "2024-04-04"
        }
      ],
      "hasHadPreviousVisas": true
    },
    "immigrationBreaches": {
      "refusedVisa": {
        "hasOccurred": false
      },
      "refusedEntry": {
        "hasOccurred": false
      },
      "overstayedVisa": {
        "hasOccurred": false
      },
      "deportedOrRemoved": {
        "hasOccurred": false
      },
      "enteredUKIllegally": {
        "hasOccurred": false
      },
      "breachedVisaConditions": {
        "hasOccurred": false
      }
    },
    "ukImmigrationViolations": {
      "illegalEntry": {
        "hasOccurred": false
      },
      "overstayedVisa": {
        "hasOccurred": false
      },
      "otherViolations": {
        "hasOccurred": false
      },
      "falseInformation": {
        "hasOccurred": false
      },
      "breachedConditions": {
        "hasOccurred": false
      }
    },
    "detailedImmigrationHistory": {
      "removal": {
        "hasOccurred": false
      },
      "deportation": {
        "hasOccurred": false
      },
      "visaRefusals": {
        "hasOccurred": false
      },
      "asylumRefusals": {
        "hasOccurred": false
      },
      "borderRefusals": {
        "hasOccurred": false
      },
      "exclusionOrBan": {
        "hasOccurred": false
      },
      "requiredToLeave": {
        "hasOccurred": false
      },
      "permissionRefusals": {
        "hasOccurred": false
      }
    }
  },
  "sponsorshipDetails": {
    "hasCoS": true,
    "socCode": "2119",
    "jobTitle": "Data Scientist",
    "sponsorName": "Quantum Analytics UK",
    "workEndDate": "2030-08-31",
    "workStartDate": "2025-09-01",
    "sponsorAddress": {
      "city": "London",
      "country": "United Kingdom",
      "postalCode": "E14 5AB",
      "addressLine1": "Level 39, One Canada Square",
      "addressLine2": "Canary Wharf"
    },
    "grossAnnualSalary": 68000,
    "isSocCodeConfirmed": true,
    "sponsorLicenceNumber": "HG5Y7T8R",
    "isJobOnImmigrationSalaryList": true,
    "certificateOfSponsorshipNumber": "C3J8J95011D"
  },
  "characterAndSecurity": {
    "criminalHistory": {
      "hasOccurred": false
    },
    "securityQuestions": {
      "warCrimes": {
        "hasBeenInvolved": false
      },
      "terroristActivities": {
        "hasBeenInvolved": false
      }
    },
    "nonUKGovernmentWork": {
      "hasBeenInvolved": false
    },
    "sensitiveEmployment": {
      "hasOccurred": false
    },
    "otherCharacterIssues": {
      "hasOccurred": false
    },
    "sensitiveOrganisations": {
      "judiciary": {
        "hasBeenInvolved": false
      },
      "armedForces": {
        "hasBeenInvolved": false
      },
      "securityServices": {
        "hasBeenInvolved": false
      },
      "mediaOrganisations": {
        "hasBeenInvolved": false
      },
      "governmentOrganisations": {
        "hasBeenInvolved": false
      }
    },
    "detailedSecurityAssessment": {
      "warCrimes": {
        "hasBeenInvolved": false
      },
      "extremistViews": {
        "hasBeenInvolved": false
      },
      "terroristViews": {
        "hasBeenInvolved": false
      },
      "terroristActivities": {
        "hasBeenInvolved": false
      },
      "extremistOrganisations": {
        "hasBeenInvolved": false
      },
      "terroristOrganisations": {
        "hasBeenInvolved": false
      }
    },
    "additionalCharacterInformation": {
      "hasOccurred": false
    }
  },
  "englishLanguageAbility": {
    "degreeDetails": {
      "degreeTitle": "MSc in Data Analytics",
      "yearOfAward": "2022",
      "countryOfAward": "Ireland",
      "awardingInstitution": "University College Dublin"
    },
    "methodOfProof": "Degree Taught in English"
  },
  "statusInApplicationCountry": {
    "statusDetails": "Turkish citizen by birth.",
    "permissionType": "I am a national of this country"
  }
}'::jsonb
WHERE id in  ('880e5c10-4504-4977-b768-86e1e037f016', '880e5c10-4504-4977-b768-86e1e037f015')
