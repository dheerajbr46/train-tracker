import { useRef, type ReactNode } from 'react';

interface Props {
  title: string;
  /** What opens it, and how that looks. */
  button: ReactNode;
  buttonClass: string;
  children: ReactNode;
}

/** A button that opens something to read over the whole screen. */
export function Dialog({ title, button, buttonClass, children }: Props) {
  const dialog = useRef<HTMLDialogElement>(null);
  return (
    <>
      <button className={buttonClass} onClick={() => dialog.current?.showModal()}>{button}</button>
      <dialog
        ref={dialog}
        className="dialog"
        aria-label={title}
        // A click on the dimmed page around it counts as one on the dialog itself.
        onClick={(event) => event.target === dialog.current && dialog.current.close()}
      >
        <header>
          <h2>{title}</h2>
          <button onClick={() => dialog.current?.close()}>Close</button>
        </header>
        {children}
      </dialog>
    </>
  );
}
