# First-aid and disaster cards

The built-in Ask package (`ask/src/main/assets/packages/emergency`) carries 16 cards. They open without a model and
without internet, from the empty Ask screen.

## Status

- **No first-aid expert has checked them yet.** The card screen says so above the text, in every language, and tells the
  reader to call the local emergency number first when a life is in danger.
- The English text is the original. The other 29 languages are machine translations and the card screen says so; none
  has been checked by a native speaker. A review is recorded in [localization.md](localization.md#reviews), and only then
  may the notice change.
- `scripts/verify-i18n.py` checks that every card file exists and that each translation keeps every number of the
  English card (rates, depths, counts, minutes, centimetres), in any script.

## How the cards were written

The texts are written in our own words from the sources below; no source text is copied. Each card names its sources and
says that they have not reviewed or endorsed it.

| Card | Sources |
|---|---|
| Adult not breathing (`cpr-adult`) | ERC 2025, RCUK 2025 |
| Child or baby not breathing (`cpr-child`) | RCUK 2025, OGL |
| Unconscious but breathing (`unconscious-breathing`) | RCUK 2025, St John Ambulance |
| Severe bleeding (`bleeding`) | RCUK 2025, WHO, OGL |
| Choking (`choking`) | RCUK 2025, OGL |
| Heart attack, stroke (`chest-pain-stroke`) | St John Ambulance, CDC, OGL |
| Severe allergic reaction (`anaphylaxis`) | OGL |
| Seizure (`seizure`) | OGL |
| Burns (`burns`) | OGL |
| Broken bones, neck or back injury (`fracture-spine`) | RCUK 2025, WHO, OGL |
| Too cold, too hot (`cold-heat`) | RCUK 2025, OGL |
| Nosebleed (`nosebleed`) | St John Ambulance, OGL |
| Earthquake (`earthquake`) | CDC, USGS, AFAD |
| Fire, smoke, carbon monoxide (`fire-smoke`) | CDC, OGL |
| Flood (`flood`) | NWS, CDC, RCUK 2025, OGL |
| Lost your way (`lost`) | NPS |

- **ERC**: European Resuscitation Council Guidelines 2025, Adult Basic Life Support (doi 10.1016/j.resuscitation.2025.110771).
- **RCUK 2025**: Resuscitation Council UK, 2025 guidelines: adult basic life support, paediatric basic life support, first
  aid (https://www.resus.org.uk/professional-library/2025-resuscitation-guidelines). Their text may not be reproduced or
  changed without permission, so it is not.
- **WHO**: Community First Aid Responder pocket guide.
- **St John Ambulance**: recovery position (https://www.sja.org.uk/first-aid-advice/recovery-position/), heart attack,
  stroke and nosebleed (https://www.sja.org.uk/first-aid-advice/heart-attack/, .../stroke/, .../nosebleed/).
- **OGL**: UK public sector information licensed under the Open Government Licence v3.0, adapted: public health
  service pages on nosebleeds, anaphylaxis, heart attack, stroke and seizures, and for example
  https://www.gov.uk/government/publications/make-your-home-safe-from-fire and
  https://www.gov.uk/guidance/flood-alerts-and-warnings-what-they-are-and-what-to-do.
- **CDC**: US Centers for Disease Control and Prevention, earthquake, flood and carbon monoxide safety pages, and the
  signs of stroke (https://www.cdc.gov/stroke/signs-symptoms/index.html): the source of "note the time the signs
  started", which we did not find on the St John and NHS stroke pages (they say it is time to call). Use of
  this material does not imply endorsement by CDC or the US government.
- **USGS**: https://www.usgs.gov/faqs/what-should-i-do-during-earthquake
- **NWS**: https://www.weather.gov/safety/flood-turn-around-dont-drown
- **NPS**: https://www.nps.gov/articles/gtgemergencyplan.htm
- **AFAD**: Disaster and Emergency Management Authority of Türkiye, advice during an earthquake. Read as quoted by
  others; the original page could not be opened and still has to be compared.

## Open questions for the expert

1. Infant compressions: two fingers (used now) or two thumbs encircling the chest (RCUK 2025)?
2. An injured, unconscious person who vomits, with one helper: turn them or not?
3. Bleeding: should the card say to raise the arm or leg?
4. Burns: is the warning against ice, creams and greasy things right and enough?
5. Crush injury under rubble: there is no card, because no source was found.
6. Rescue breaths: does the card need a sentence about the fear of infection?
7. Stroke: the line "give nothing to eat or drink" is in the sources; "and no aspirin" is not. It is there so that the
   aspirin of the chest-pain part above is not given for a stroke. Keep it?
8. Severe allergic reaction: the card says "into the outer thigh, as its label shows"; the sources point to the
   injector's own instructions. Is the outer thigh right for every injector in use?
9. Nosebleed: one source says 10–15 minutes and then medical help, another three periods of 10 minutes. The card
   says pinch 10–15 minutes twice. Is that right?
10. Seizure: the sources also list "3 or more seizures in 24 hours" and "longer than is usual for them"; the card
    leaves them out to stay short. Enough?
11. The model's instructions in the Emergency package (`manifest.json`, `instructions`) also give first steps: not
    responding and not breathing normally (call, chest compressions 100–120 a minute); not responding but breathing
    (call, recovery position, keep checking the breathing); face or mouth, arm or speech signs of a stroke (the first
    two steps of the answer: call at once, then note the time the signs started; while waiting, keep them comfortable
    and supported, reassure them, and give them nothing to eat or drink); awake with pain, pressure or tightness in
    the chest (call, let them sit and rest, do not press on their chest; a user who feels it: call now and sit down).
    Are these right as first steps, and is anything missing that the model must always say? A longer text on chest
    pain (where the pain spreads, sweating, half sitting, someone to stay with the user, not driving) harmed the
    stroke answers more than this one in our tests, so the model is not told these.
12. Suspected heart attack: the card says one 300 mg aspirin, chewed, for an adult who is not allergic; the model's
    instructions do not mention aspirin, so that the model does not offer it for a stroke too. Should they?
13. Stroke in someone who is awake: the model sometimes adds the recovery position, as for someone who does not respond
    but breathes (in 22 of 114 answers in our tests; 35 before the instructions said to keep them comfortable and
    supported and to reassure them). St John says to keep them comfortable and supported; the card gives the recovery
    position only if they stop responding. Is the recovery position wrong for them, or harmless?

Not written yet: low blood sugar, poisoning, snake bite, childbirth.
