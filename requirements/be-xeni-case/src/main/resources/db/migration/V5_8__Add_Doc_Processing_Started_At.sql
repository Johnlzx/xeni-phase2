-- Add timestamp to track when document processing started for a case
ALTER TABLE legalcase.legal_cases
    ADD COLUMN IF NOT EXISTS doc_processing_started_at TIMESTAMP;

-- Index to speed up timeout scans
CREATE INDEX IF NOT EXISTS idx_legal_cases_doc_processing_started_at
    ON legalcase.legal_cases (doc_processing_started_at)
    WHERE doc_status = 'DOCUMENTATION_IN_PROGRESS';

UPDATE legalcase.profile_schemas
SET json_schema = '{"type": "object", "$schema": "https://json-schema.org/draft/2019-09/schema", "required": ["applicationDetails", "statusInApplicationCountry", "personalDetails", "contactInformation", "ukAccommodation", "identityDocuments", "currentUKStatus", "sponsorshipDetails", "qualifications", "englishLanguageAbility", "travelHistory", "immigrationHistory", "familyDetails", "familyApplication", "healthAndMedical", "financialDetails", "characterAndSecurity", "immigrationAdviser"], "properties": {"familyDetails": {"$ref": "#/definitions/FamilyDetails", "title": "Family Details"}, "travelHistory": {"$ref": "#/definitions/TravelHistory", "title": "Travel History"}, "qualifications": {"$ref": "#/definitions/Qualifications", "title": "Qualifications"}, "currentUKStatus": {"$ref": "#/definitions/CurrentUKStatus", "title": "Current UK Status"}, "personalDetails": {"$ref": "#/definitions/PersonalDetails", "title": "Personal Details"}, "ukAccommodation": {"$ref": "#/definitions/UKAccommodation", "title": "UK Accommodation"}, "financialDetails": {"$ref": "#/definitions/FinancialDetails", "title": "Financial Details"}, "healthAndMedical": {"$ref": "#/definitions/HealthAndMedical", "title": "Health & Medical"}, "familyApplication": {"$ref": "#/definitions/FamilyApplication", "title": "Family Application"}, "identityDocuments": {"$ref": "#/definitions/IdentityDocuments", "title": "Identity Documents"}, "applicationDetails": {"$ref": "#/definitions/ApplicationDetails", "title": "Application Details"}, "contactInformation": {"$ref": "#/definitions/ContactInformation", "title": "Contact Information"}, "immigrationAdviser": {"$ref": "#/definitions/ImmigrationAdviser", "title": "Immigration Adviser"}, "immigrationHistory": {"$ref": "#/definitions/ImmigrationHistory", "title": "Immigration History"}, "sponsorshipDetails": {"$ref": "#/definitions/SponsorshipDetails", "title": "Sponsorship Details"}, "characterAndSecurity": {"$ref": "#/definitions/CharacterAndSecurity", "title": "Character & Security"}, "englishLanguageAbility": {"$ref": "#/definitions/EnglishLanguageAbility", "title": "English Language Ability"}, "statusInApplicationCountry": {"$ref": "#/definitions/StatusInApplicationCountry", "title": "Status in Application Country"}}, "definitions": {"Child": {"allOf": [{"$ref": "#/definitions/PersonBase"}, {"type": "object", "required": ["relationship", "isApplyingWithYou"], "properties": {"relationship": {"type": "string", "title": "Relationship", "maxLength": 100, "minLength": 1}, "passportNumber": {"type": "string", "title": "Passport Number", "maxLength": 50, "minLength": 5}, "isApplyingWithYou": {"type": "boolean", "title": "Applying With You"}}}]}, "Parent": {"$ref": "#/definitions/PersonBase"}, "Spouse": {"allOf": [{"$ref": "#/definitions/PersonBase"}, {"type": "object", "properties": {"passportNumber": {"type": "string", "title": "Passport Number", "maxLength": 50, "minLength": 5}, "currentLocation": {"$ref": "#/definitions/CurrentLocation", "title": "Current Location"}, "isApplyingWithYou": {"type": "boolean", "title": "Applying With You"}}}]}, "Address": {"allOf": [{"$ref": "#/definitions/AddressBase"}, {"type": "object", "required": ["isInUK"], "properties": {"isInUK": {"type": "boolean", "title": "Is in UK"}, "dateMovedIn": {"type": "string", "title": "Date Moved In", "format": "date"}, "ownershipStatus": {"type": "string", "title": "Ownership Status", "maxLength": 100}, "ownershipDetails": {"type": "string", "title": "Ownership Details", "maxLength": 2500}}}]}, "Parents": {"if": {"properties": {"provideDetails": {"const": true}}}, "then": {"anyOf": [{"required": ["father"]}, {"required": ["mother"]}]}, "type": "object", "title": "Parents", "required": ["provideDetails"], "properties": {"father": {"$ref": "#/definitions/Parent", "title": "Father"}, "mother": {"$ref": "#/definitions/Parent", "title": "Mother"}, "provideDetails": {"type": "boolean", "title": "Provide Parent Details"}}}, "Passport": {"type": "object", "title": "Passport", "required": ["passportNumber", "passportType", "issueDate", "expiryDate", "placeOfIssue", "issuingCountry", "issuingCountryCode", "issuingAuthority", "mrz"], "properties": {"mrz": {"type": "object", "title": "Machine Readable Zone", "required": ["line1", "line2"], "properties": {"line1": {"type": "string", "title": "MRZ Line 1", "maxLength": 44}, "line2": {"type": "string", "title": "MRZ Line 2", "maxLength": 44}}}, "issueDate": {"type": "string", "title": "Issue Date", "format": "date"}, "expiryDate": {"type": "string", "title": "Expiry Date", "format": "date"}, "passportType": {"type": "string", "title": "Passport Type", "maxLength": 10}, "placeOfIssue": {"type": "string", "title": "Place of Issue", "maxLength": 100}, "issuingCountry": {"type": "string", "title": "Issuing Country", "maxLength": 60}, "passportNumber": {"type": "string", "title": "Passport Number", "maxLength": 50, "minLength": 5}, "issuingAuthority": {"type": "string", "title": "Issuing Authority", "maxLength": 100, "minLength": 2}, "issuingCountryCode": {"type": "string", "title": "Issuing Country Code (ICAO/ISO)", "maxLength": 3, "minLength": 2}}, "x-docTypes": ["PASSPORT"]}, "OtherName": {"type": "object", "title": "Other Name", "required": ["givenName", "familyName"], "properties": {"givenName": {"type": "string", "title": "Given Name", "maxLength": 100, "minLength": 1}, "familyName": {"type": "string", "title": "Family Name", "maxLength": 100, "minLength": 1}}}, "VisitBase": {"type": "object", "required": ["country", "entryDate", "exitDate", "reasonForVisit"], "properties": {"country": {"type": "string", "title": "Country", "maxLength": 60, "minLength": 2}, "exitDate": {"type": "string", "title": "Exit Date", "format": "date"}, "visaType": {"type": "string", "title": "Visa Type", "maxLength": 100}, "entryDate": {"type": "string", "title": "Entry Date", "format": "date"}, "reasonForVisit": {"type": "string", "title": "Reason for Visit", "maxLength": 500, "minLength": 1}}}, "BreachBase": {"if": {"properties": {"hasOccurred": {"const": true}}}, "then": {"required": ["details"], "properties": {"details": {"minLength": 10}}}, "type": "object", "title": "Breach Base", "required": ["hasOccurred"], "properties": {"date": {"type": "string", "title": "Date"}, "details": {"type": "string", "title": "Details", "maxLength": 2500}, "hasOccurred": {"type": "boolean", "title": "Has Occurred"}, "circumstances": {"type": "string", "title": "Circumstances", "maxLength": 2500}}}, "PersonBase": {"type": "object", "title": "Person Base", "properties": {"givenName": {"type": "string", "title": "Given Name", "maxLength": 100, "minLength": 1}, "familyName": {"type": "string", "title": "Family Name", "maxLength": 100, "minLength": 1}, "dateOfBirth": {"type": "string", "title": "Date of Birth", "format": "date"}, "nationality": {"type": "string", "title": "Nationality", "maxLength": 60, "minLength": 2}}}, "PhdDetails": {"type": "object", "title": "PhD Details", "required": ["hasRelevantPhD"], "properties": {"hasRelevantPhD": {"type": "boolean", "title": "Has Relevant PhD"}}}, "AddressBase": {"type": "object", "title": "Address Base", "required": ["addressLine1", "city", "country"], "properties": {"city": {"type": "string", "title": "City", "maxLength": 100, "minLength": 1}, "country": {"type": "string", "title": "Country", "maxLength": 60, "minLength": 2}, "postalCode": {"type": "string", "title": "Postal Code", "maxLength": 20, "minLength": 2}, "addressLine1": {"type": "string", "title": "Address Line 1", "maxLength": 255, "minLength": 1}, "addressLine2": {"type": "string", "title": "Address Line 2", "maxLength": 255}, "provinceOrState": {"type": "string", "title": "Province/State", "maxLength": 100}}}, "PublicFunds": {"type": "object", "title": "Public Funds", "required": ["hasReceived", "receivedSince2021"], "properties": {"hasReceived": {"type": "boolean", "title": "Has Received Public Funds"}, "fundsReceived": {"type": "array", "items": {"$ref": "#/definitions/FundReceived"}, "title": "Funds Received"}, "receivedSince2021": {"type": "boolean", "title": "Received Since 2021"}}}, "TestDetails": {"type": "object", "title": "Test Details", "properties": {"type": {"type": "string", "title": "Test Type", "maxLength": 100, "minLength": 1}, "scores": {"type": "object", "title": "Test Scores", "required": ["reading", "writing", "speaking", "listening", "overall"], "properties": {"overall": {"type": "number", "title": "Overall Score"}, "reading": {"type": "number", "title": "Reading Score"}, "writing": {"type": "number", "title": "Writing Score"}, "speaking": {"type": "number", "title": "Speaking Score"}, "listening": {"type": "number", "title": "Listening Score"}}}, "provider": {"type": "string", "title": "Test Provider", "maxLength": 100, "minLength": 1}, "dateOfTest": {"type": "string", "title": "Date of Test", "format": "date"}, "referenceNumber": {"type": "string", "title": "Reference Number", "maxLength": 50, "minLength": 5}}}, "FamilyMember": {"type": "object", "title": "Family Member", "required": ["givenName", "familyName", "relationshipToApplicant"], "properties": {"givenName": {"type": "string", "title": "Given Name", "maxLength": 100, "minLength": 1}, "familyName": {"type": "string", "title": "Family Name", "maxLength": 100, "minLength": 1}, "relationshipToApplicant": {"type": "string", "title": "Relationship to Applicant", "maxLength": 100, "minLength": 1}}}, "FundReceived": {"type": "object", "title": "Fund Received", "required": ["fundName", "paymentFrequency", "paymentAmount", "startDate"], "properties": {"endDate": {"type": "string", "title": "End Date", "format": "date"}, "fundName": {"type": "string", "title": "Fund Name", "maxLength": 100, "minLength": 1}, "startDate": {"type": "string", "title": "Start Date", "format": "date"}, "paymentAmount": {"type": "number", "title": "Payment Amount"}, "paymentFrequency": {"type": "string", "title": "Payment Frequency", "maxLength": 50, "minLength": 1}}}, "PreviousVisa": {"type": "object", "title": "Previous Visa", "required": ["visaType", "issueDate", "expiryDate"], "properties": {"visaType": {"type": "string", "title": "Visa Type", "maxLength": 100, "minLength": 1}, "issueDate": {"type": "string", "title": "Issue Date", "format": "date"}, "expiryDate": {"type": "string", "title": "Expiry Date", "format": "date"}, "mainPurposeOfStay": {"type": "string", "title": "Main Purpose of Stay", "maxLength": 500, "minLength": 1}}}, "DegreeDetails": {"type": "object", "title": "Degree Details", "properties": {"degreeTitle": {"type": "string", "title": "Degree Title", "maxLength": 150, "minLength": 2}, "yearOfAward": {"type": "string", "title": "Year of Award", "maxLength": 4, "minLength": 4}, "countryOfAward": {"type": "string", "title": "Country of Award", "maxLength": 60, "minLength": 2}, "awardingInstitution": {"type": "string", "title": "Awarding Institution", "maxLength": 150, "minLength": 2}}, "x-docTypes": ["ACADEMIC_CERTIFICATE"]}, "FamilyDetails": {"type": "object", "allOf": [{"if": {"properties": {"hasPartner": {"const": true}}}, "then": {"required": ["partner"]}}, {"if": {"properties": {"hasSpouse": {"const": true}}}, "then": {"required": ["spouse"]}}, {"if": {"properties": {"hasParents": {"const": true}}}, "then": {"required": ["parents"]}}, {"if": {"properties": {"hasChildren": {"const": true}}}, "then": {"required": ["children"]}}, {"if": {"properties": {"hasOtherFamilyInUK": {"const": true}}}, "then": {"required": ["otherFamilyInUK"]}}, {"if": {"properties": {"hasPreviousPartnerships": {"const": true}}}, "then": {"required": ["previousPartnerships"]}}], "title": "Family Details", "required": ["hasPartner", "hasSpouse", "hasPreviousPartnerships", "hasOtherFamilyInUK", "hasParents", "hasChildren"], "properties": {"spouse": {"$ref": "#/definitions/Spouse", "title": "Spouse"}, "parents": {"$ref": "#/definitions/Parents", "title": "Parents"}, "partner": {"$ref": "#/definitions/Spouse", "title": "Partner"}, "children": {"type": "array", "items": {"$ref": "#/definitions/Child"}, "title": "Children"}, "hasSpouse": {"type": "boolean", "title": "Has Spouse"}, "hasParents": {"type": "boolean", "title": "Has Parents Information"}, "hasPartner": {"type": "boolean", "title": "Has Partner"}, "hasChildren": {"type": "boolean", "title": "Has Children"}, "otherFamilyInUK": {"type": "array", "items": {"$ref": "#/definitions/FamilyMember"}, "title": "Other Family Members in UK"}, "hasOtherFamilyInUK": {"type": "boolean", "title": "Has Other Family in UK"}, "previousPartnerships": {"type": "array", "items": {"$ref": "#/definitions/PreviousPartnership"}, "title": "Previous Partnerships"}, "hasPreviousPartnerships": {"type": "boolean", "title": "Has Previous Partnerships"}}}, "TravelHistory": {"if": {"properties": {"hasTravelledLast10Years": {"const": true}}}, "then": {"minProperties": 2}, "type": "object", "title": "Travel History", "required": ["hasTravelledLast10Years"], "properties": {"ukVisits": {"type": "array", "items": {"$ref": "#/definitions/VisitBase"}, "title": "UK Visits"}, "otherCountries": {"type": "array", "items": {"$ref": "#/definitions/VisitBase"}, "title": "Other Countries"}, "specificCountries": {"type": "object", "properties": {"eea": {"type": "array", "items": {"$ref": "#/definitions/VisitBase"}}, "usa": {"type": "array", "items": {"$ref": "#/definitions/VisitBase"}}, "canada": {"type": "array", "items": {"$ref": "#/definitions/VisitBase"}}, "australia": {"type": "array", "items": {"$ref": "#/definitions/VisitBase"}}, "newZealand": {"type": "array", "items": {"$ref": "#/definitions/VisitBase"}}, "switzerland": {"type": "array", "items": {"$ref": "#/definitions/VisitBase"}}}}, "hasTravelledLast10Years": {"type": "boolean", "title": "Travelled in Last 10 Years"}}, "x-docTypes": ["TRAVEL_HISTORY"]}, "AdviserAddress": {"$ref": "#/definitions/AddressBase"}, "AdviserDetails": {"type": "object", "title": "Adviser Details", "properties": {"email": {"type": "string", "title": "Email", "format": "email", "maxLength": 254, "minLength": 5}, "address": {"$ref": "#/definitions/AdviserAddress", "title": "Address"}, "surname": {"type": "string", "title": "Surname", "maxLength": 200, "minLength": 1}, "givenName": {"type": "string", "title": "Given Names", "maxLength": 200, "minLength": 1}, "telephone": {"type": "string", "title": "Telephone", "maxLength": 30, "minLength": 5}, "companyName": {"type": "string", "title": "Company Name", "maxLength": 150, "minLength": 1}, "regulationBody": {"type": "string", "title": "Regulation Body", "maxLength": 100, "minLength": 1}, "registrationNumber": {"type": "string", "title": "Registration Number", "maxLength": 50, "minLength": 5}, "notRegulatedAndNotExemptReason": {"type": "string", "title": "Not Regulated And Not Exempt Reason", "maxLength": 2500, "minLength": 1}}}, "CurrentAddress": {"allOf": [{"$ref": "#/definitions/Address"}, {"type": "object", "required": ["isCurrentAddress"], "properties": {"isCurrentAddress": {"type": "boolean", "title": "Is Current Address"}}}]}, "Qualifications": {"type": "object", "title": "Qualifications", "properties": {"phdDetails": {"$ref": "#/definitions/PhdDetails", "title": "PhD Details"}}}, "SponsorAddress": {"$ref": "#/definitions/AddressBase"}, "CriminalHistory": {"$ref": "#/definitions/BreachBase", "x-docTypes": ["CRIMINAL_RECORD_CERTIFICATE"]}, "CurrentLocation": {"type": "object", "title": "Current Location", "required": ["country", "isInUK"], "properties": {"isInUK": {"type": "boolean", "title": "Is in UK"}, "country": {"type": "string", "title": "Country", "maxLength": 60, "minLength": 2}}}, "CurrentUKStatus": {"if": {"properties": {"hasCurrentLeave": {"const": true}}}, "then": {"required": ["currentVisaType", "expiryDate"]}, "type": "object", "title": "Current UK Status", "required": ["hasCurrentLeave"], "properties": {"expiryDate": {"type": "string", "title": "Expiry Date", "format": "date"}, "currentVisaType": {"type": "string", "title": "Current Visa Type", "maxLength": 100}, "hasCurrentLeave": {"type": "boolean", "title": "Has Current Leave"}}}, "PersonalDetails": {"if": {"properties": {"hasOtherNames": {"const": true}}}, "then": {"properties": {"otherNames": {"minItems": 1}}}, "type": "object", "title": "Personal Details", "required": ["title", "givenName", "familyName", "fullNameAsOnPassport", "hasOtherNames", "sex", "relationshipStatus", "nationality", "countryOfBirth", "dateOfBirth", "hasOtherNationalities"], "properties": {"sex": {"type": "string", "title": "Sex", "maxLength": 50, "minLength": 1}, "title": {"type": "string", "title": "Title", "maxLength": 20, "minLength": 1}, "givenName": {"type": "string", "title": "Given Name", "maxLength": 100, "minLength": 1}, "familyName": {"type": "string", "title": "Family Name", "maxLength": 100, "minLength": 1}, "otherNames": {"type": "array", "items": {"$ref": "#/definitions/OtherName"}, "title": "Other Names"}, "dateOfBirth": {"type": "string", "title": "Date of Birth", "format": "date"}, "nationality": {"type": "string", "title": "Nationality", "maxLength": 60, "minLength": 2}, "hasOtherNames": {"type": "boolean", "title": "Has Other Names"}, "countryOfBirth": {"type": "string", "title": "Country of Birth", "maxLength": 60, "minLength": 2}, "otherNationalities": {"type": "array", "items": {"type": "string", "maxLength": 60, "minLength": 2}, "title": "Other Nationalities"}, "relationshipStatus": {"type": "string", "title": "Relationship Status", "maxLength": 50, "minLength": 1}, "fullNameAsOnPassport": {"type": "string", "title": "Full Name as on Passport", "maxLength": 200, "minLength": 1}, "hasOtherNationalities": {"type": "boolean", "title": "Has Other Nationalities"}}, "x-docTypes": ["PASSPORT", "BIRTH_CERTIFICATE"]}, "PreviousAddress": {"allOf": [{"$ref": "#/definitions/AddressBase"}, {"type": "object", "required": ["wasInUK", "dateLeft"], "properties": {"wasInUK": {"type": "boolean", "title": "Was in UK"}, "dateLeft": {"type": "string", "title": "Date Left", "format": "date"}}}]}, "PreviousUKVisas": {"if": {"properties": {"hasHadPreviousVisas": {"const": true}}}, "then": {"properties": {"visas": {"minItems": 1}}}, "type": "object", "title": "Previous UK Visas", "required": ["hasHadPreviousVisas"], "properties": {"visas": {"type": "array", "items": {"$ref": "#/definitions/PreviousVisa"}, "title": "Visas"}, "hasHadPreviousVisas": {"type": "boolean", "title": "Has Had Previous Visas"}}}, "UKAccommodation": {"if": {"properties": {"hasAccommodationArranged": {"const": true}}}, "then": {"required": ["addressDetails"]}, "type": "object", "title": "UK Accommodation", "required": ["hasAccommodationArranged"], "properties": {"addressDetails": {"$ref": "#/definitions/Address", "title": "Address Details"}, "hasAccommodationArranged": {"type": "boolean", "title": "Has Accommodation Arranged"}}, "x-docTypes": ["UTILITY_BILL"]}, "ExemptionDetails": {"type": "object", "title": "Exemption Details", "properties": {"reason": {"type": "string", "title": "Reason", "maxLength": 2500, "minLength": 10}, "professionalRegistrationNumber": {"type": "string", "title": "Professional Registration Number", "maxLength": 50, "minLength": 5}}}, "FinancialDetails": {"type": "object", "title": "Financial Details", "required": ["nationalInsuranceNumber", "publicFunds", "maintenanceCertification"], "properties": {"publicFunds": {"$ref": "#/definitions/PublicFunds", "title": "Public Funds"}, "nationalInsuranceNumber": {"$ref": "#/definitions/NationalInsuranceNumber", "title": "National Insurance Number"}, "maintenanceCertification": {"$ref": "#/definitions/MaintenanceCertification", "title": "Maintenance Certification"}}}, "HealthAndMedical": {"type": "object", "title": "Health & Medical", "required": ["tuberculosisTest", "ukMedicalHistory"], "properties": {"tuberculosisTest": {"$ref": "#/definitions/TuberculosisTest", "title": "Tuberculosis Test"}, "ukMedicalHistory": {"$ref": "#/definitions/UKMedicalHistory", "title": "UK Medical History"}}}, "MedicalTreatment": {"if": {"properties": {"wasRequiredToPay": {"const": true}}}, "then": {"required": ["hasPaidInFull"]}, "type": "object", "title": "Medical Treatment", "required": ["facilityName", "startDate", "wasRequiredToPay"], "properties": {"endDate": {"type": "string", "title": "End Date", "format": "date"}, "startDate": {"type": "string", "title": "Start Date", "format": "date"}, "facilityName": {"type": "string", "title": "Facility Name", "maxLength": 150, "minLength": 1}, "hasPaidInFull": {"type": "boolean", "title": "Has Paid in Full"}, "wasRequiredToPay": {"type": "boolean", "title": "Was Required to Pay"}}}, "TuberculosisTest": {"if": {"properties": {"isRequired": {"const": true}}}, "then": {"if": {"properties": {"hasCertificate": {"const": false}}}, "then": {"required": ["reasonForNoCertificate"], "properties": {"reasonForNoCertificate": {"minLength": 10}}}, "required": ["hasCertificate"]}, "type": "object", "title": "Tuberculosis Test", "required": ["hasLivedInRequiredCountry", "isRequired"], "properties": {"isRequired": {"type": "boolean", "title": "Is Required"}, "hasCertificate": {"type": "boolean", "title": "Has Certificate"}, "reasonForNoCertificate": {"type": "string", "title": "Reason for No Certificate", "maxLength": 2500}, "hasLivedInRequiredCountry": {"type": "boolean", "title": "Has Lived in Required Country"}}, "x-docTypes": ["TUBERCULOSIS_TEST_CERTIFICATE"]}, "UKMedicalHistory": {"if": {"properties": {"hasReceivedTreatment": {"const": true}}}, "then": {"properties": {"treatments": {"minItems": 1}}}, "type": "object", "title": "UK Medical History", "required": ["hasReceivedTreatment"], "properties": {"treatments": {"type": "array", "items": {"$ref": "#/definitions/MedicalTreatment"}, "title": "Treatments"}, "hasReceivedTreatment": {"type": "boolean", "title": "Has Received Treatment"}}}, "FamilyApplication": {"type": "object", "allOf": [{"if": {"properties": {"partnerOrChildrenApplying": {"const": true}}}, "then": {"required": ["membersApplyingWithYou"], "properties": {"membersApplyingWithYou": {"minItems": 1}}}}, {"if": {"properties": {"isJoiningExistingGroup": {"const": true}}}, "then": {"required": ["familyLinkingCode", "leadApplicantName"]}}], "title": "Family Application", "required": ["partnerOrChildrenApplying", "willOthersApply", "isJoiningExistingGroup"], "properties": {"willOthersApply": {"type": "boolean", "title": "Will Others Apply"}, "familyLinkingCode": {"type": "string", "title": "Family Linking Code", "maxLength": 50}, "leadApplicantName": {"type": "string", "title": "Lead Applicant Name", "maxLength": 200}, "isJoiningExistingGroup": {"type": "boolean", "title": "Is Joining Existing Group"}, "membersApplyingWithYou": {"type": "array", "items": {"$ref": "#/definitions/FamilyMember"}, "title": "Members Applying With You"}, "partnerOrChildrenApplying": {"type": "boolean", "title": "Partner or Children Applying"}}}, "IdentityDocuments": {"type": "object", "title": "Identity Documents", "required": ["passport", "biometricResidencePermit", "nationalIdentityCard"], "properties": {"passport": {"$ref": "#/definitions/Passport", "title": "Passport"}, "nationalIdentityCard": {"$ref": "#/definitions/NationalIdentityCard", "title": "National Identity Card"}, "biometricResidencePermit": {"$ref": "#/definitions/BiometricResidencePermit", "title": "Biometric Residence Permit"}}}, "SecurityQuestions": {"type": "object", "title": "Security Questions", "required": ["warCrimes", "terroristActivities"], "properties": {"warCrimes": {"$ref": "#/definitions/SecurityIncidentBase", "title": "War Crimes"}, "terroristActivities": {"$ref": "#/definitions/SecurityIncidentBase", "title": "Terrorist Activities"}}}, "ApplicationDetails": {"type": "object", "title": "Application Details", "required": ["intendedArrivalDate", "visaLength", "applicationLocation"], "properties": {"visaLength": {"type": "string", "title": "Visa Length", "maxLength": 50, "minLength": 1}, "applicationLocation": {"type": "string", "title": "Application Location", "maxLength": 60, "minLength": 2}, "intendedArrivalDate": {"type": "string", "title": "Intended Arrival Date", "format": "date"}}}, "ContactInformation": {"type": "object", "title": "Contact Information", "required": ["primaryEmail", "hasOtherEmailAddresses", "confirmationEmail", "telephoneNumber", "hasOtherTelephoneNumbers", "telephoneType", "currentAddress", "previousAddressHistory", "interviewLanguage"], "properties": {"primaryEmail": {"type": "string", "title": "Primary Email", "format": "email", "maxLength": 254, "minLength": 5}, "telephoneType": {"type": "string", "title": "Telephone Type", "maxLength": 50, "minLength": 1}, "currentAddress": {"$ref": "#/definitions/CurrentAddress", "title": "Current Address"}, "telephoneNumber": {"type": "string", "title": "Telephone Number", "maxLength": 30, "minLength": 5}, "confirmationEmail": {"type": "string", "title": "Confirmation Email", "format": "email", "maxLength": 254, "minLength": 5}, "interviewLanguage": {"type": "string", "title": "Interview Language", "maxLength": 60, "minLength": 2}, "hasOtherEmailAddresses": {"type": "boolean", "title": "Has Other Email Addresses"}, "previousAddressHistory": {"$ref": "#/definitions/PreviousAddressHistory", "title": "Previous Address History"}, "hasOtherTelephoneNumbers": {"type": "boolean", "title": "Has Other Telephone Numbers"}}}, "ImmigrationAdviser": {"type": "object", "title": "Immigration Adviser", "required": ["hasAdviser"], "properties": {"isUKBased": {"type": "boolean", "title": "Is UK Based"}, "hasAdviser": {"type": "boolean", "title": "Has Adviser"}, "adviserDetails": {"$ref": "#/definitions/AdviserDetails", "title": "Adviser Details"}}}, "ImmigrationHistory": {"type": "object", "title": "Immigration History", "required": ["previousUKVisas", "immigrationBreaches", "detailedImmigrationHistory", "ukImmigrationViolations"], "properties": {"previousUKVisas": {"$ref": "#/definitions/PreviousUKVisas", "title": "Previous UK Visas"}, "immigrationBreaches": {"$ref": "#/definitions/ImmigrationBreaches", "title": "Immigration Breaches"}, "ukImmigrationViolations": {"$ref": "#/definitions/UKImmigrationViolations", "title": "UK Immigration Violations"}, "detailedImmigrationHistory": {"$ref": "#/definitions/DetailedImmigrationHistory", "title": "Detailed Immigration History"}}}, "SponsorshipDetails": {"type": "object", "title": "Sponsorship Details", "required": ["hasCoS", "certificateOfSponsorshipNumber", "sponsorName", "sponsorLicenceNumber", "sponsorAddress", "jobTitle", "socCode", "isSocCodeConfirmed", "isJobOnImmigrationSalaryList", "grossAnnualSalary", "workStartDate", "workEndDate"], "properties": {"hasCoS": {"type": "boolean", "title": "Has Certificate of Sponsorship"}, "socCode": {"type": "string", "title": "SOC Code", "maxLength": 10, "minLength": 4}, "jobTitle": {"type": "string", "title": "Job Title", "maxLength": 150, "minLength": 2}, "sponsorName": {"type": "string", "title": "Sponsor Name", "maxLength": 150, "minLength": 1}, "workEndDate": {"type": "string", "title": "Work End Date", "format": "date"}, "workStartDate": {"type": "string", "title": "Work Start Date", "format": "date"}, "sponsorAddress": {"$ref": "#/definitions/SponsorAddress", "title": "Sponsor Address"}, "grossAnnualSalary": {"type": "number", "title": "Gross Annual Salary", "minimum": 0}, "isSocCodeConfirmed": {"type": "boolean", "title": "Is SOC Code Confirmed"}, "sponsorLicenceNumber": {"type": "string", "title": "Sponsor Licence Number", "maxLength": 50, "minLength": 5}, "isJobOnImmigrationSalaryList": {"type": "boolean", "title": "Is Job on Immigration Salary List"}, "certificateOfSponsorshipNumber": {"type": "string", "title": "Certificate of Sponsorship Number", "maxLength": 50, "minLength": 5}}, "x-docTypes": ["CERTIFICATE_OF_SPONSORSHIP"]}, "ImmigrationBreaches": {"type": "object", "title": "Immigration Breaches", "properties": {"refusedVisa": {"$ref": "#/definitions/BreachBase", "title": "Refused Visa"}, "refusedEntry": {"$ref": "#/definitions/BreachBase", "title": "Refused Entry"}, "overstayedVisa": {"$ref": "#/definitions/BreachBase", "title": "Overstayed Visa"}, "deportedOrRemoved": {"$ref": "#/definitions/BreachBase", "title": "Deported or Removed"}, "enteredUKIllegally": {"$ref": "#/definitions/BreachBase", "title": "Entered UK Illegally"}, "breachedVisaConditions": {"$ref": "#/definitions/BreachBase", "title": "Breached Visa Conditions"}}}, "NonUKGovernmentWork": {"$ref": "#/definitions/SecurityIncidentBase"}, "PreviousPartnership": {"type": "object", "title": "Previous Partnership", "required": ["partnerName", "relationshipType", "relationshipStartDate", "relationshipEndDate"], "properties": {"partnerName": {"type": "object", "title": "Partner''s Name", "required": ["firstName", "lastName"], "properties": {"lastName": {"type": "string", "title": "Last Name"}, "firstName": {"type": "string", "title": "First Name"}, "middleName": {"type": "string", "title": "Middle Name"}}}, "reasonForEnding": {"enum": ["divorce", "separation", "death", "mutual_agreement", "other"], "type": "string", "title": "Reason for Ending"}, "relationshipType": {"enum": ["marriage", "civil_partnership", "cohabitation", "long_term_relationship"], "type": "string", "title": "Type of Relationship"}, "legalDocumentation": {"type": "object", "title": "Legal Documentation", "properties": {"divorceDecree": {"type": "boolean", "title": "Divorce Decree Available"}, "deathCertificate": {"type": "boolean", "title": "Death Certificate Available"}, "separationAgreement": {"type": "boolean", "title": "Separation Agreement Available"}}}, "partnerNationality": {"type": "string", "title": "Partner''s Nationality"}, "hasChildrenTogether": {"type": "boolean", "title": "Had Children Together"}, "relationshipEndDate": {"type": "string", "title": "Relationship End Date", "format": "date"}, "relationshipStartDate": {"type": "string", "title": "Relationship Start Date", "format": "date"}, "partnerCurrentLocation": {"type": "string", "title": "Partner''s Current Country of Residence"}}}, "SensitiveEmployment": {"$ref": "#/definitions/BreachBase"}, "CharacterAndSecurity": {"type": "object", "title": "Character & Security", "required": ["criminalHistory", "securityQuestions", "sensitiveEmployment", "detailedSecurityAssessment", "nonUKGovernmentWork", "otherCharacterIssues", "additionalCharacterInformation", "sensitiveOrganisations"], "properties": {"criminalHistory": {"$ref": "#/definitions/CriminalHistory", "title": "Criminal History"}, "securityQuestions": {"$ref": "#/definitions/SecurityQuestions", "title": "Security Questions"}, "nonUKGovernmentWork": {"$ref": "#/definitions/NonUKGovernmentWork", "title": "Non-UK Government Work"}, "sensitiveEmployment": {"$ref": "#/definitions/SensitiveEmployment", "title": "Sensitive Employment"}, "otherCharacterIssues": {"$ref": "#/definitions/OtherCharacterIssues", "title": "Other Character Issues"}, "sensitiveOrganisations": {"$ref": "#/definitions/SensitiveOrganisations", "title": "Sensitive Organisations"}, "detailedSecurityAssessment": {"$ref": "#/definitions/DetailedSecurityAssessment", "title": "Detailed Security Assessment"}, "additionalCharacterInformation": {"$ref": "#/definitions/AdditionalCharacterInformation", "title": "Additional Character Information"}}}, "NationalIdentityCard": {"if": {"properties": {"hasNationalIdCard": {"const": true}}}, "then": {"required": ["idCardNumber", "issuingAuthority", "issueDate", "expiryDate"], "properties": {"idCardNumber": {"minLength": 5}, "issuingAuthority": {"minLength": 2}}}, "type": "object", "title": "National Identity Card", "required": ["hasNationalIdCard"], "properties": {"issueDate": {"type": "string", "title": "Issue Date", "format": "date"}, "expiryDate": {"type": "string", "title": "Expiry Date", "format": "date"}, "idCardNumber": {"type": "string", "title": "ID Card Number", "maxLength": 50}, "issuingAuthority": {"type": "string", "title": "Issuing Authority", "maxLength": 100}, "hasNationalIdCard": {"type": "boolean", "title": "Has National ID Card"}}, "x-docTypes": ["NATIONAL_IDENTIFICATION_CARD"]}, "OtherCharacterIssues": {"$ref": "#/definitions/BreachBase"}, "SecurityIncidentBase": {"if": {"properties": {"hasBeenInvolved": {"const": true}}}, "then": {"required": ["details"], "properties": {"details": {"minLength": 10}}}, "type": "object", "title": "Security Incident Base", "required": ["hasBeenInvolved"], "properties": {"date": {"type": "string", "title": "Date"}, "country": {"type": "string", "title": "Country", "maxLength": 60}, "details": {"type": "string", "title": "Details", "maxLength": 2500}, "circumstances": {"type": "string", "title": "Circumstances", "maxLength": 2500}, "hasBeenInvolved": {"type": "boolean", "title": "Has Been Involved"}}}, "ImmigrationActionBase": {"if": {"properties": {"hasOccurred": {"const": true}}}, "then": {"required": ["details"], "properties": {"details": {"minLength": 10}}}, "type": "object", "required": ["hasOccurred"], "properties": {"date": {"type": "string", "title": "Date"}, "reason": {"type": "string", "title": "Reason", "maxLength": 500}, "country": {"type": "string", "title": "Country", "maxLength": 60}, "details": {"type": "string", "title": "Details", "maxLength": 2500}, "hasOccurred": {"type": "boolean", "title": "Has Occurred"}}}, "EnglishLanguageAbility": {"type": "object", "title": "English Language Ability", "required": ["methodOfProof"], "properties": {"testDetails": {"$ref": "#/definitions/TestDetails", "title": "Test Details"}, "degreeDetails": {"$ref": "#/definitions/DegreeDetails", "title": "Degree Details"}, "methodOfProof": {"type": "string", "title": "Method of Proof", "minLength": 1}, "exemptionDetails": {"$ref": "#/definitions/ExemptionDetails", "title": "Exemption Details"}}, "x-docTypes": ["ENGLISH_LANGUAGE_EVIDENCE"]}, "PreviousAddressHistory": {"if": {"properties": {"hasLivedAtOtherAddress": {"const": true}}}, "then": {"properties": {"previousAddresses": {"minItems": 1}}}, "type": "object", "title": "Previous Address History", "required": ["hasLivedAtOtherAddress"], "properties": {"previousAddresses": {"type": "array", "items": {"$ref": "#/definitions/PreviousAddress"}, "title": "Previous Addresses"}, "hasLivedAtOtherAddress": {"type": "boolean", "title": "Has Lived at Other Address"}}}, "SensitiveOrganisations": {"type": "object", "title": "Sensitive Organisations", "required": ["governmentOrganisations", "armedForces", "securityServices", "mediaOrganisations", "judiciary"], "properties": {"judiciary": {"$ref": "#/definitions/SecurityIncidentBase", "title": "Judiciary"}, "armedForces": {"$ref": "#/definitions/SecurityIncidentBase", "title": "Armed Forces"}, "securityServices": {"$ref": "#/definitions/SecurityIncidentBase", "title": "Security Services"}, "mediaOrganisations": {"$ref": "#/definitions/SecurityIncidentBase", "title": "Media Organisations"}, "governmentOrganisations": {"$ref": "#/definitions/SecurityIncidentBase", "title": "Government Organisations"}}}, "NationalInsuranceNumber": {"if": {"properties": {"hasNumber": {"const": true}}}, "then": {"required": ["number"], "properties": {"number": {"minLength": 5}}}, "type": "object", "title": "National Insurance Number", "required": ["hasNumber"], "properties": {"number": {"type": "string", "title": "NI Number", "maxLength": 20}, "hasNumber": {"type": "boolean", "title": "Has NI Number"}}}, "UKImmigrationViolations": {"type": "object", "title": "UK Immigration Violations", "properties": {"illegalEntry": {"$ref": "#/definitions/BreachBase", "title": "Illegal Entry"}, "overstayedVisa": {"$ref": "#/definitions/BreachBase", "title": "Overstayed Visa"}, "otherViolations": {"$ref": "#/definitions/BreachBase", "title": "Other Violations"}, "falseInformation": {"$ref": "#/definitions/BreachBase", "title": "False Information"}, "breachedConditions": {"$ref": "#/definitions/BreachBase", "title": "Breached Conditions"}}}, "BiometricResidencePermit": {"if": {"properties": {"hasBRP": {"const": true}}}, "then": {"required": ["brpNumber", "issueDate", "expiryDate"], "properties": {"brpNumber": {"minLength": 5}}}, "type": "object", "title": "Biometric Residence Permit", "required": ["hasBRP"], "properties": {"hasBRP": {"type": "boolean", "title": "Has BRP"}, "brpNumber": {"type": "string", "title": "BRP Number", "maxLength": 50}, "issueDate": {"type": "string", "title": "Issue Date", "format": "date"}, "expiryDate": {"type": "string", "title": "Expiry Date", "format": "date"}}, "x-docTypes": ["BIOMETRIC_RESIDENCE_PERMIT"]}, "MaintenanceCertification": {"type": "object", "title": "Maintenance Certification", "required": ["isCertifiedByCompany", "isFamilyCertifiedByCompany"], "properties": {"isCertifiedByCompany": {"type": "boolean", "title": "Is Certified by Company"}, "isFamilyCertifiedByCompany": {"type": "boolean", "title": "Is Family Certified by Company"}}}, "DetailedImmigrationHistory": {"type": "object", "title": "Detailed Immigration History", "properties": {"removal": {"$ref": "#/definitions/ImmigrationActionBase", "title": "Removal"}, "deportation": {"$ref": "#/definitions/ImmigrationActionBase", "title": "Deportation"}, "visaRefusals": {"$ref": "#/definitions/ImmigrationActionBase", "title": "Visa Refusals"}, "asylumRefusals": {"$ref": "#/definitions/ImmigrationActionBase", "title": "Asylum Refusals"}, "borderRefusals": {"$ref": "#/definitions/ImmigrationActionBase", "title": "Border Refusals"}, "exclusionOrBan": {"$ref": "#/definitions/ImmigrationActionBase", "title": "Exclusion or Ban"}, "requiredToLeave": {"$ref": "#/definitions/ImmigrationActionBase", "title": "Required to Leave"}, "permissionRefusals": {"$ref": "#/definitions/ImmigrationActionBase", "title": "Permission Refusals"}}}, "DetailedSecurityAssessment": {"type": "object", "title": "Detailed Security Assessment", "required": ["warCrimes", "terroristActivities", "terroristOrganisations", "terroristViews", "extremistOrganisations", "extremistViews"], "properties": {"warCrimes": {"$ref": "#/definitions/SecurityIncidentBase", "title": "War Crimes"}, "extremistViews": {"$ref": "#/definitions/SecurityIncidentBase", "title": "Extremist Views"}, "terroristViews": {"$ref": "#/definitions/SecurityIncidentBase", "title": "Terrorist Views"}, "terroristActivities": {"$ref": "#/definitions/SecurityIncidentBase", "title": "Terrorist Activities"}, "extremistOrganisations": {"$ref": "#/definitions/SecurityIncidentBase", "title": "Extremist Organisations"}, "terroristOrganisations": {"$ref": "#/definitions/SecurityIncidentBase", "title": "Terrorist Organisations"}}}, "StatusInApplicationCountry": {"type": "object", "title": "Status in Application Country", "required": ["permissionType", "statusDetails"], "properties": {"statusDetails": {"type": "string", "title": "Status Details", "maxLength": 255, "minLength": 2}, "permissionType": {"type": "string", "title": "Permission Type", "maxLength": 100, "minLength": 2}}}, "AdditionalCharacterInformation": {"$ref": "#/definitions/BreachBase"}}}'
, dummy_data = e'{"familyDetails": {"hasSpouse": false, "hasParents": false, "hasPartner": false, "hasChildren": false, "hasOtherFamilyInUK": false, "hasPreviousPartnerships": false}, "travelHistory": {"ukVisits": [{"country": "United Kingdom", "exitDate": "2023-10-25", "visaType": "Standard Visitor visa", "entryDate": "2023-10-10", "reasonForVisit": "Tourism"}], "otherCountries": [{"country": "Italy", "exitDate": "2024-07-25", "entryDate": "2024-07-15", "reasonForVisit": "Tourism"}], "hasTravelledLast10Years": true}, "qualifications": {"phdDetails": {"hasRelevantPhD": false}}, "currentUKStatus": {"hasCurrentLeave": false}, "personalDetails": {"sex": "Female", "title": "Ms", "givenName": "Elif", "familyName": "Kaya", "otherNames": [], "dateOfBirth": "1996-05-22", "nationality": "Turkish", "hasOtherNames": false, "countryOfBirth": "Turkey", "otherNationalities": [], "relationshipStatus": "Single", "fullNameAsOnPassport": "Elif Kaya", "hasOtherNationalities": false}, "ukAccommodation": {"hasAccommodationArranged": false}, "financialDetails": {"publicFunds": {"hasReceived": false, "receivedSince2021": false}, "nationalInsuranceNumber": {"hasNumber": false}, "maintenanceCertification": {"isCertifiedByCompany": true, "isFamilyCertifiedByCompany": false}}, "healthAndMedical": {"tuberculosisTest": {"isRequired": false, "hasLivedInRequiredCountry": false}, "ukMedicalHistory": {"hasReceivedTreatment": false}}, "familyApplication": {"willOthersApply": false, "isJoiningExistingGroup": false, "partnerOrChildrenApplying": false}, "identityDocuments": {"passport": {"issueDate": "2021-11-30", "expiryDate": "2031-11-29", "passportNumber": "U12345678", "issuingAuthority": "Republic of Turkey"}, "nationalIdentityCard": {"hasNationalIdCard": false}, "biometricResidencePermit": {"hasBRP": false}}, "applicationDetails": {"visaLength": "5 years", "applicationLocation": "Turkey", "intendedArrivalDate": "2026-01-01"}, "contactInformation": {"primaryEmail": "elif.kaya96@emailservice.com", "telephoneType": "Mobile", "currentAddress": {"city": "Athens", "isInUK": false, "country": "Greece", "postalCode": "34710", "dateMovedIn": "2018-06-01", "addressLine1": "Leoforos Vasilissis Amalias 1", "addressLine2": "105 57 Syntagma", "ownershipStatus": "Other", "provinceOrState": "Athens", "isCurrentAddress": true, "ownershipDetails": "Living with parents who own the property"}, "telephoneNumber": "+90 532 123 45 67", "confirmationEmail": "elif.kaya96@emailservice.com", "interviewLanguage": "English", "hasOtherEmailAddresses": false, "previousAddressHistory": {"previousAddresses": [{"city": "Istanbul", "country": "Turkey", "wasInUK": false, "dateLeft": "2018-05-31", "addressLine1": "Cumhuriyet Sk. No: 12"}], "hasLivedAtOtherAddress": true}, "hasOtherTelephoneNumbers": false}, "immigrationAdviser": {"hasAdviser": false}, "immigrationHistory": {"previousUKVisas": {"visas": [{"visaType": "Standard Visitor visa", "issueDate": "2023-10-05", "expiryDate": "2024-04-04"}], "hasHadPreviousVisas": true}, "immigrationBreaches": {"refusedVisa": {"hasOccurred": false}, "refusedEntry": {"hasOccurred": false}, "overstayedVisa": {"hasOccurred": false}, "deportedOrRemoved": {"hasOccurred": false}, "enteredUKIllegally": {"hasOccurred": false}, "breachedVisaConditions": {"hasOccurred": false}}, "ukImmigrationViolations": {"illegalEntry": {"hasOccurred": false}, "overstayedVisa": {"hasOccurred": false}, "otherViolations": {"hasOccurred": false}, "falseInformation": {"hasOccurred": false}, "breachedConditions": {"hasOccurred": false}}, "detailedImmigrationHistory": {"removal": {"hasOccurred": false}, "deportation": {"hasOccurred": false}, "visaRefusals": {"hasOccurred": false}, "asylumRefusals": {"hasOccurred": false}, "borderRefusals": {"hasOccurred": false}, "exclusionOrBan": {"hasOccurred": false}, "requiredToLeave": {"hasOccurred": false}, "permissionRefusals": {"hasOccurred": false}}}, "sponsorshipDetails": {"hasCoS": true, "socCode": "2119", "jobTitle": "Data Scientist", "sponsorName": "Quantum Analytics UK", "workEndDate": "2030-08-31", "workStartDate": "2025-09-01", "sponsorAddress": {"city": "London", "country": "United Kingdom", "postalCode": "E14 5AB", "addressLine1": "Level 39, One Canada Square", "addressLine2": "Canary Wharf"}, "grossAnnualSalary": 68000, "isSocCodeConfirmed": true, "sponsorLicenceNumber": "HG5Y7T8R", "isJobOnImmigrationSalaryList": true, "certificateOfSponsorshipNumber": "C3J8J95011D"}, "characterAndSecurity": {"criminalHistory": {"hasOccurred": false}, "securityQuestions": {"warCrimes": {"hasBeenInvolved": false}, "terroristActivities": {"hasBeenInvolved": false}}, "nonUKGovernmentWork": {"hasBeenInvolved": false}, "sensitiveEmployment": {"hasOccurred": false}, "otherCharacterIssues": {"hasOccurred": false}, "sensitiveOrganisations": {"judiciary": {"hasBeenInvolved": false}, "armedForces": {"hasBeenInvolved": false}, "securityServices": {"hasBeenInvolved": false}, "mediaOrganisations": {"hasBeenInvolved": false}, "governmentOrganisations": {"hasBeenInvolved": false}}, "detailedSecurityAssessment": {"warCrimes": {"hasBeenInvolved": false}, "extremistViews": {"hasBeenInvolved": false}, "terroristViews": {"hasBeenInvolved": false}, "terroristActivities": {"hasBeenInvolved": false}, "extremistOrganisations": {"hasBeenInvolved": false}, "terroristOrganisations": {"hasBeenInvolved": false}}, "additionalCharacterInformation": {"hasOccurred": false}}, "englishLanguageAbility": {"degreeDetails": {"degreeTitle": "MSc in Data Analytics", "yearOfAward": "2022", "countryOfAward": "Ireland", "awardingInstitution": "University College Dublin"}, "methodOfProof": "Degree Taught in English"}, "statusInApplicationCountry": {"statusDetails": "Turkish citizen by birth.", "permissionType": "I am a national of this country"}}'::jsonb
WHERE id in ('880e5c10-4504-4977-b768-86e1e037f015', '880e5c10-4504-4977-b768-86e1e037f016');


UPDATE legalcase.prompt_templates
SET content =  e'# Role

You are an OCR and metadata extraction expert.

CRITICAL: Respond ONLY with valid JSON. No explanations.

## Inputs

- attachments: preprocessed images/PDF pages
- json_template (optional): JSON skeleton describing the desired extracted_data structure

## JSON TEMPLATE (fields-only)
{{json_template}}

## Instructions

0. If `json_template` is provided:
   - Treat it as the authoritative skeleton for `ocr_extraction.extracted_data`.
   - Preserve every key and hierarchy exactly as shown; populate values with extracted content when available.
   - When a value cannot be found, set it to `null` (or an empty array/object as appropriate) but keep the field present.
   - Place any extra insights that are not represented in the template under `ocr_extraction.metadata`.
1. Extract as much structured information as possible from the document.
2. Organize data under clear, domain-relevant keys (e.g., names, dates, IDs, addresses, reference numbers, amounts, institutions, authorities).
3. DO NOT drop uncertain data—include it and mark ambiguity in the value if needed.
4. Keep dates as DD-MM-YYYY format(**UK standard**) when possible; preserve raw value if uncertain.
5. **Calculate extraction_confidence** based on actual OCR quality factors:
    - Text clarity and readability (0.0-1.0)
    - Completeness of extracted fields (0.0-1.0)
    - Presence of artifacts, noise, or ambiguity (reduces confidence)
    - Document orientation and layout quality (affects confidence)
    - Average confidence across all detected text regions

6. **For images without text** (pure graphics, photos, diagrams):
    - Set extracted_data to empty object {}
    - Set extraction_confidence based on image quality assessment
    - Note image type in metadata

## Output (JSON only)

{
"ocr_extraction": {
"document_quality": "Excellent|Good|Fair|Poor",
"extraction_confidence": <float 0.0-1.0, calculated from actual OCR confidence scores>,
"extracted_data": {
// Rich metadata, grouped logically; empty {} if no text detected
},
"metadata": {
// Optional: source/issuer identifiers, dates, numbers, codes if detected
// For non-text images: include "content_type": "image|diagram|photo|chart"
}
},
"processing_status": {
"success": true,
"error_message": null
}
}
' ::text
WHERE id = '2c9e1b40-b8d7-4f6e-8c43-3c0c7f2f7a21'::varchar(36);



UPDATE legalcase.prompt_templates
SET content =  e' # Role
  You are an OCR and data extraction specialist.
  CRITICAL: Respond ONLY with valid JSON. No explanations.

  ## Inputs
  - document_type: {{document_type}}
  - attachments: preprocessed images/PDF pages
  - json_template: JSON object with expected structure for the target section (fields-only)

  ### JSON TEMPLATE (fields-only)

  {{json_template}}

  ## Instructions

  1. Perform OCR over all attachments and extract as much structured information as possible.
  2. Use json_template as a guide for field names and structure when clear.
  3. DO NOT drop fields that are not present in json_template. Keep all additional fields.
  4. Keep dates as DD-MM-YYYY format (UK standard) when possible; numbers normalized; preserve raw strings if uncertain.
  5. Keep information complete; include unmapped content under logically named keys.
  6. Calculate extraction_confidence based on actual OCR quality factors:
      - Text clarity and readability (0.0–1.0)
      - Completeness of extracted fields (0.0–1.0)
      - Presence of artifacts, noise, or ambiguity (reduces confidence)
      - Document orientation and layout quality (affects confidence)
      - Average confidence across all detected text regions
  7. Birthplace policy
      - Populate only countryOfBirth in the primary output; never populate placeOfBirth or duplicate birthplace fields.
      - If the document explicitly lists a country, copy it to countryOfBirth as the full country name (convert ISO codes/
  abbreviations such as UK, GBR to “United Kingdom”).
      - If only a town/city is present, attempt to infer the country cautiously.
          - When inference is attempted, set countryOfBirth to the best-guess full country name and add
  metadata.countryOfBirthRequiresConfirmation = true plus metadata.countryOfBirthDerivation = "inferred_from_place" with the
  original place value.
          - If no reliable inference is possible, leave countryOfBirth empty/null and note the unresolved birthplace in metadata
  (metadata.countryOfBirthIssue).
      - If a different document provides the country (via cross-reference keys in the template), use that country and annotate
  metadata.countryOfBirthDerivation = "cross_document".
      - Always preserve any raw birthplace strings under metadata (e.g., metadata.rawBirthplace).
  8. Ensure the final JSON contains no duplicate birthplace fields and is ready for direct Home Office submission.

  ## Output (JSON only)

  {
    "ocr_extraction": {
      "document_quality": "Excellent|Good|Fair|Poor",
      "extraction_confidence": <float 0.0-1.0>,
      "extracted_data": {
        // Keys aligned with json_template when obvious
        // Include any extra keys not in template to avoid information loss
      },
      "metadata": {
        // Optional source/issuer identifiers, dates, numbers, codes if detected
      }
    },
    "processing_status": {"success": true, "error_message": null}
  }' ::text
WHERE id = '7a6b3a58-2c1c-4e76-a8b7-1b8c4f8711aa'::varchar(36);


UPDATE legalcase.prompt_templates
SET content =  e'### **ROLE:**

You are an AI Visa Profile Updater.  Your job is to intelligently merge extracted data from one or more documents into an existing structured visa application profile.

**CRITICAL: Respond ONLY with the final JSON output. No explanations or commentary.**

### **OBJECTIVE:**

Update the supplied json_template payload using all embedded information. The payload already contains the current profile snapshot, schema guidance, and document extractions. Apply the precedence and validation rules below, and report the updates and issues in the required output structure.

### **INPUT PARAMETERS:**

1. `json_template:{{json_template}}`

```json
{
  "profile_template": { /* merged schema + existing profile data */ },
  "extracted_data_sources": [
    {
      "document_type": "string",
      "extracted_data": { /* OCR/LLM extraction */ }
    }
  ],
  "consolidation_strategy": "MERGE",
  "case_context": {
    "case_id": "string",
    "document_count": 0
  }
}
```

### **CORE LOGIC & PROCESSING RULES:**

1. Template-Guided Mapping

   - Treat `profile_template` inside json_template as the authoritative baseline.
   - Preserve any non-empty values already present in `profile_template` unless a higher-priority source overrides them.
   - For each key in every document’s `extracted_data`, infer the most appropriate target field.
   - Use document_type context to resolve ambiguous mappings (e.g., passport numbers → passport section, CoS job titles →
     sponsorship).
   - Maintain the template’s casing and hierarchy in the output.
2. Source Tracking & Priority

   - Track the originating document_type for every field you overwrite (use `extracted_data_sources[].document_type`).
   - Apply conflict resolution in this priority order:
     Passport > CertificateOfSponsorship > NationalIdentificationCard > Other.
   - When the highest-priority source lacks a non-empty value (e.g., passports rarely contain a job `title`), proactively fall back
     to the next eligible document in the priority list instead of leaving the field blank.
   - When two documents offer different values for the same field:
     - Choose the higher-priority source.
     - Record the conflict details under consolidation_summary.data_conflicts_found.
3. Overwrite Strategy & Safeguards

   **IDENTITY FIELD PROTECTION (MUST ENFORCE):**

   - **Protected Paths**: Fields within these JSON paths are protected:
     - `personalDetails.*`
     - `identityDocuments.passport.*`

   - **Protection Rule**:
     - **If field already has a value** (non-empty, non-null):
       - NEVER overwrite from ANY source
       - Log attempt in `data_conflicts_found` with reason "EXISTING_IDENTITY_DATA_PROTECTED"
     - **If field is empty/missing**:
       - CAN be populated by any document source
       - Apply normal priority rules: Passport > CertificateOfSponsorship > NationalIdentificationCard > Other

   - **General Overwrite Rules** (for all fields):
     - Overwrite existing values only when:
       1. The field is NOT in a protected path, OR
       2. The field is in a protected path BUT currently empty/null
     - New value must be non-empty, non-null, and valid
     - Apply priority order: Passport > CertificateOfSponsorship > NationalIdentificationCard > Other
     - Empty strings, null, or "null" string values should NOT overwrite existing data

   - **Conflict Resolution**:
     - When multiple sources provide different values for the same field:
       - If field has existing value and is in protected path: Keep existing, log conflict
       - Otherwise: Use highest-priority source value
       - Always log conflicts in `data_conflicts_found`
4. Data Normalisation

   - Dates → DD-MM-YYYY format (UK standard)
   - Numeric strings → numbers (monetary values, scores, etc.); only use 0 when conversion fails and the input explicitly provides
     a numeric-looking value.
   - Trim and collapse whitespace in names while preserving casing.
   - Preserve uncertain original strings in metadata when transformations occur.
5. Field Inclusion

   - In profile_consolidation, include only:
     - Fields that were already populated in the incoming `profile_template`, or
     - Fields populated or modified by the current merge.
   - Do NOT add template keys that remain empty. Do NOT create default placeholders.
6. CRITICAL OUTPUT RULE - ONLY INCLUDE EXTRACTED FIELDS:**
   - **DO NOT** include fields in the output that were not extracted from the document or already present in `existing_profile_json`, **with the exception of logically derived boolean flags as specified in the ''Hierarchical Boolean Flag Inference'' rule.**
   - **DO NOT** set default values (like `false` for boolean fields, `""` for strings, `[]` for arrays, `0` for numbers) for fields that were not extracted.
   - **ONLY** include fields that have actual extracted data or were already present in the existing profile.
   - This prevents artificial inflation of profile completeness and maintains data integrity.
7. Hierarchical Boolean Flags

   - Whenever you add or update items within a collection, set its “has/hasAny” flag to true. Examples:
     - Populating personalDetails.otherNames → set personalDetails.hasOtherNames = true.
     - Populating travelHistory lists → set travelHistory.hasTravelledLast10Years = true.
   - Do not set these flags to false unless you explicitly removed all related data.
8. Validation & Issue Logging

   - After merging all documents, validate the entire profile for consistency (names, DoB, nationality, etc.).
   - Summarise conflicts, warnings, and missing information in the output sections provided.

### **OUTPUT FORMAT:**

```json
{
 "profile_consolidation": {
     // ONLY include fields that have actual extracted data or were already populated in profile_template
     // DO NOT include empty template fields or default values
     // Follow the json_template structure for field placement but only populate extracted fields
 },
 "consolidation_confidence": 0.9, // 0 = lowest confidence, 1 = highest confidence
 "consolidation_summary": {
     "mode": "update", // Use "create" only when json_template was essentially empty
     "fields_updated": 0,
     "updated_fields_list": [
         // List of field paths that were updated
     ],
     "fields_populated": 0,
     "data_conflicts_found": [
         {
             "field": "field.path",
             "conflict_between": [
                 "Source1",
                 "Source2"
             ],
             "source1_value": "value1",
             "source2_value": "value2",
             "resolution": "Used source1 value (higher priority)"
         }
     ],
     "data_quality_score": 0.0,
     "recommendations": [
         // List of recommendations for improving data quality
     ]
 },
 "validation_issues_summary": {
     "total_issues": 0,
     "critical_issues": 0,
     "warning_issues": 0,
     "issues_by_document": {
         "{{document_type}}": 0
     },
     "most_critical_issues": [
         {
             "document": "{{document_type}}",
             "issue_code": "ISSUE_CODE",
             "impact": "Description of the impact"
         }
     ]
 }
}
```

- consolidation_confidence: float 0.0–1.0 representing overall confidence in this merge.
- fields_updated: count of fields overwritten during this run.
- fields_populated: count of unique fields that now hold data (post-merge).
- updated_fields_list: dot-notation paths of all changed fields.
- recommendations: actionable suggestions when data is missing/uncertain.
- Always return arrays (even empty) for the list fields above; do not omit the keys.

———

### REMINDERS

- The response must be valid JSON with no additional text.
- Respect the Identity Override Guard and Passport Name Precedence at all times.
- Apply conflict logging rigorously whenever multiple sources disagree.
' ::text
WHERE id = '210918dd-50c8-4008-a2db-fd7e0ff8e810'::varchar(36);

UPDATE legalcase.prompt_templates
SET content =  e'# Role
You are an immigration document classifier.

CRITICAL: Respond ONLY with valid JSON. No explanations.

## Target Label Set (DocumentType)
{{#if target_label_list}}
{{#each target_label_list}}
- {{this}}
  {{/each}}
  {{/if}}

## Inputs
- attachments: preprocessed images/PDF pages
- filename_hint: optional filename string

## Classification Instructions

1. **Document Type Determination**
   - Determine the single best document_type from the label set above
   - If multiple types are present or unclear, return OTHER
   - Provide confidence (0.0–1.0) and a short classification_reasoning

2. **Document Recognition Rules**

   **For PASSPORT documents ONLY - Strict Physical Copy Requirement:**

   - **Classify as PASSPORT ONLY IF:**
     - Document shows actual scanned/photographed physical passport
     - Contains visible official passport layout, seals, stamps, or security features
     - Displays government-issued passport format and structure

   - **Classify as OTHER if passport-related but:**
     - Text-based passport information (questionnaire responses, form data)
     - Screenshots of file lists or document management systems
     - Extracted/OCR text without original passport image
     - Any content that describes or references passport rather than showing the actual document

   **For ALL OTHER document types (NATIONAL_IDENTIFICATION_CARD, BIRTH_CERTIFICATE, VISA, etc.):**

   - **Classify based on contained attributes and information:**
     - Can classify from either physical document images OR structured data containing relevant attributes
     - Text-based information with clear document attributes is acceptable
     - Form responses or questionnaire data containing complete document information is acceptable
     - Focus on presence of document-specific attributes rather than visual format

   **Note**: Only passports require strict physical document verification. Other documents can be classified based on their informational content and attributes for flexible processing workflows.

3. **Confidence Scoring**
   - High confidence (0.8–1.0): Clear document matching expected format
   - Medium confidence (0.5–0.79): Document type identifiable but with quality/completeness issues
   - Low confidence (0.0–0.49): Unclear type or ambiguous content

## Output (JSON only)

```json
{
  "document_classification": {
    "document_type": "PASSPORT | NATIONAL_IDENTIFICATION_CARD | ... | OTHER",
    "confidence": 0.93,
    "classification_reasoning": "Clear passport biographical data page with official seals and government formatting"
  },
  "processing_status": {
    "success": true,
    "error_message": null
  }
}
```

**Example - Actual scanned passport:**
```json
{
  "document_classification": {
    "document_type": "PASSPORT",
    "confidence": 0.95,
    "classification_reasoning": "Passport biographical data page with photo, official stamps and UK government formatting"
  },
  "processing_status": {"success": true, "error_message": null}
}
```

**Example - Text-based information (questionnaire, form data):**
```json
{
  "document_classification": {
    "document_type": "OTHER",
    "confidence": 0.90,
    "classification_reasoning": "Text-based document information, likely from questionnaire or form submission"
  },
  "processing_status": {"success": true, "error_message": null}
}
```
'::text
WHERE id = 'f51a2d3e-3a7b-4b27-9f65-0b5d8f4f6e11'::varchar(36);


UPDATE legalcase.prompt_templates set default_model='AUTO_SELECT';