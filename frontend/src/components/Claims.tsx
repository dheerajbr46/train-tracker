import { CLAIMS, type Claim, type ClaimId } from '../trips/claims';
import { Dialog } from './Dialog';

/** What a passenger can ask for. What applies right now comes first. */
export function Claims({ now }: { now: ClaimId[] }) {
  const applies = now.map((id) => CLAIMS.find((claim) => claim.id === id)!);
  const others = CLAIMS.filter((claim) => !now.includes(claim.id));
  return (
    <Dialog title="What you can claim" button={applies.length ? 'See what you can claim' : 'What can I claim?'} buttonClass={applies.length ? 'claim-button' : ''}>
      {applies.length > 0 && <h3 className="section-title">For this trip now</h3>}
      {applies.map((claim) => <ClaimDetails key={claim.id} claim={claim} open />)}
      <h3 className="section-title">{applies.length ? 'Other situations' : 'If something goes wrong'}</h3>
      {others.map((claim) => <ClaimDetails key={claim.id} claim={claim} />)}
      <h3 className="section-title">Help on any train</h3>
      <ul className="help">
        <li><b>Call 139</b> for safety, medical help, cleaning and complaints. You can also use <a href="https://railmadad.indianrailways.gov.in" target="_blank" rel="noreferrer">Rail Madad</a>.</li>
        <li><b>Wake-up call:</b> ask 139 for a "destination alert" with your PNR. It works at night.</li>
      </ul>
      <p className="muted">
        A TDR is IRCTC's form for asking for money back. You find it under your booked tickets. The railways decide each claim, and it can
        take weeks. Vande Bharat Sleeper and Amrit Bharat II trains have stricter rules, so check those with IRCTC. Rules
        checked on 29 December 2026.
      </p>
    </Dialog>
  );
}

function ClaimDetails({ claim, open }: { claim: Claim; open?: boolean }) {
  return (
    <details className="claim" open={open}>
      <summary>{claim.title}</summary>
      <dl>
        <dt>You get</dt><dd>{claim.get}</dd>
        <dt>What to do</dt><dd>{claim.how}</dd>
        {claim.deadline && <><dt>Deadline</dt><dd><b>{claim.deadline}</b></dd></>}
        <dt>Source</dt><dd><a href={claim.source.url} target="_blank" rel="noreferrer">{claim.source.name}</a></dd>
      </dl>
    </details>
  );
}
