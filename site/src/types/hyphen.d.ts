// The "hyphen" package ships Liang's hyphenation patterns without type declarations.
declare module 'hyphen/*' {
  interface Options {
    /** Inserted at the break points; a soft hyphen (U+00AD) by default. */
    hyphenChar?: string;
    minWordLength?: number;
    exceptions?: string[];
  }
  const hyphenator: {
    hyphenateSync(text: string, options?: Options): string;
  };
  export default hyphenator;
}
